package com.yieldzero.prototype.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.*
import com.yieldzero.design.components.YieldZeroModalBottomSheet
import com.yieldzero.design.tokens.YieldZeroIconVectors
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.collectAsState
import com.yieldzero.design.components.NavDestination
import com.yieldzero.design.components.YieldZeroInsets.yieldZeroModalInsets
import com.yieldzero.design.components.YieldZeroInsets.yieldZeroStatusBarPadding
import com.yieldzero.design.components.YieldZeroNavigationBar
import com.yieldzero.design.theme.YieldZeroTheme
import com.yieldzero.prototype.data.BackupRestoreService
import com.yieldzero.prototype.data.DatabaseService
import com.yieldzero.prototype.data.SampleData
import com.yieldzero.prototype.gatea.db.DriverFactory
import com.yieldzero.prototype.model.AppSettingsState
import com.yieldzero.prototype.model.FallbackAppSettingsStore
import com.yieldzero.prototype.model.LocalAppSettings
import com.yieldzero.prototype.model.Quadrant
import com.yieldzero.prototype.model.Subtask
import com.yieldzero.prototype.model.Task
import com.yieldzero.prototype.model.TaskOrdering
import com.yieldzero.prototype.sync.network.SyncCoordinator
import com.yieldzero.prototype.gatea.domain.currentTimeMillis
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterialApi::class)
@Composable
fun YieldZeroApp(
    driverFactory: DriverFactory? = null,
    desktopController: DesktopAppController? = null,
    onContentReady: () -> Unit = {},
    onExit: () -> Unit = {},
    databaseService: DatabaseService? = null
) {
    val coroutineScope = rememberCoroutineScope()
    val scaffoldState = rememberScaffoldState()

    // -------------------------------------------------------------------------
    // Persistent SQLite Database Service (offloaded to Dispatchers.IO)
    // -------------------------------------------------------------------------
    var asyncDbService by remember(driverFactory, databaseService) {
        mutableStateOf(databaseService ?: DatabaseService.getInstance())
    }
    var asyncSyncCoordinator by remember(driverFactory, databaseService) { mutableStateOf<SyncCoordinator?>(null) }

    LaunchedEffect(driverFactory, databaseService) {
        if (driverFactory == null) {
            onContentReady()
            val existingDb = asyncDbService
            if (existingDb != null && databaseService == null && asyncSyncCoordinator == null) {
                asyncSyncCoordinator = withContext(Dispatchers.IO) {
                    SyncCoordinator.getOrCreate(existingDb)
                }
            }
            return@LaunchedEffect
        }

        val resolvedService = withContext(Dispatchers.IO) {
            val service = asyncDbService ?: DatabaseService.initialize(driverFactory)
            service.seedInitialHabitsIfFresh(SampleData.initialHabits)
            service
        }
        asyncDbService = resolvedService
        onContentReady()

        // Defer KeyStore/crypto identity & sockets until initial UI frame is unblocked
        if (asyncSyncCoordinator == null) {
            asyncSyncCoordinator = withContext(Dispatchers.IO) {
                SyncCoordinator.getOrCreate(resolvedService)
            }
        }
    }

    if (driverFactory != null && asyncDbService == null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
        )
        return
    }

    val dbService = asyncDbService

    val backupRestoreService = remember(driverFactory, dbService) {
        if (driverFactory != null && dbService != null) {
            BackupRestoreService(
                driverFactory = driverFactory,
                database = dbService.database,
                dbService = dbService
            )
        } else null
    }

    val syncCoordinator = asyncSyncCoordinator

    val calendarEntries by (dbService?.calendarEntries?.collectAsState() ?: remember { mutableStateOf(emptyMap()) })

    val persistedTasks by (dbService?.tasks?.collectAsState() ?: remember { mutableStateOf(emptyList()) })
    val persistedHabits by (dbService?.habits?.collectAsState() ?: remember { mutableStateOf(emptyList()) })
    val persistedHabitCompletions by (dbService?.habitCompletions?.collectAsState() ?: remember { mutableStateOf(emptyMap()) })
    val settingsState by (dbService?.settingsState?.collectAsState() ?: FallbackAppSettingsStore.state.collectAsState())

    // -------------------------------------------------------------------------
    // Top-Level State
    // -------------------------------------------------------------------------
    var currentNavDestination by remember { mutableStateOf(NavDestination.Home) } // Always opens on Home / Matrix
    var currentToolDestination by remember { mutableStateOf<ToolScreenDestination?>(null) }

    // Domain State (mirrors persisted SQLite StateFlow directly when dbService is active;
    // falls back to in-memory lists starting empty only when dbService == null)
    var inMemoryTasks by remember { mutableStateOf<List<Task>>(emptyList()) }
    var inMemoryHabits by remember { mutableStateOf<List<com.yieldzero.prototype.model.Habit>>(emptyList()) }
    var inMemoryTaskSeq by remember { mutableStateOf(0L) }
    val tasks = if (dbService != null) TaskOrdering.sortTasks(persistedTasks) else inMemoryTasks
    val habits = if (dbService != null) persistedHabits else inMemoryHabits
    var showCompleted by remember { mutableStateOf(true) }

    // Dialog & Sheet States
    var selectedTaskForDetails by remember { mutableStateOf<Task?>(null) }
    var displayedTaskForDetails by remember { mutableStateOf<Task?>(null) }
    var taskSheetSessionId by remember { mutableStateOf(0L) }
    var isQuickAddOpen by remember { mutableStateOf(false) }
    var isSettingsOpen by remember { mutableStateOf(false) }

    fun openTaskDetails(task: Task) {
        if (selectedTaskForDetails == null) {
            taskSheetSessionId++
        }
        displayedTaskForDetails = task
        selectedTaskForDetails = task
    }

    // Undo Stack State (handles rapid/multi-task deletions without data loss)
    val undoStack = remember { mutableStateListOf<Task>() }

    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    var lastBackPressTimestamp by remember { mutableStateOf(0L) }

    /**
     * Centralized in-app back navigation handler executing strictly prioritized resolution:
     * 1) Dismiss software keyboard & clear input focus.
     * 2) If dialog/modal open (e.g. SettingsDialog) -> dismiss dialog.
     * 3) If QuickAdd open -> close QuickAdd, return to Matrix.
     * 4) If TaskDetail open -> close it, return to Matrix.
     * 5) If on Calendar -> return to Tools (or originating screen).
     * 6) If on Countdown/Pomodoro -> return to Tools (without stopping background timer).
     * 7) If on Stopwatch -> return to Tools (without stopping background stopwatch).
     * 8) If on Habits -> return to Tools.
     * 9) If on Tools Hub -> return to Home/Matrix.
     * 10) At root Home/Matrix -> deliberate double-tap exit within 2000ms (never silent crash/exit).
     */
    fun handleBackNavigation(): Boolean {
        // Priority 1: Clear keyboard focus & dismiss software keyboard
        focusManager.clearFocus()
        keyboardController?.hide()

        // Priority 2: Dismiss Settings dialog
        if (isSettingsOpen) {
            isSettingsOpen = false
            return true
        }

        // Priority 3: Close QuickAdd sheet
        if (isQuickAddOpen) {
            isQuickAddOpen = false
            return true
        }

        // Priority 4: Close Task Details sheet
        if (selectedTaskForDetails != null) {
            selectedTaskForDetails = null
            return true
        }

        // Priority 5: Exit Calendar back to Tools Hub
        if (currentToolDestination == ToolScreenDestination.CALENDAR) {
            currentToolDestination = null
            return true
        }

        // Priority 6: Exit Timer back to Tools Hub (TimerEngine runs in background)
        if (currentToolDestination == ToolScreenDestination.TIMER) {
            currentToolDestination = null
            return true
        }

        // Priority 7: Exit Stopwatch back to Tools Hub (Stopwatch runs in background)
        if (currentToolDestination == ToolScreenDestination.STOPWATCH) {
            currentToolDestination = null
            return true
        }

        // Priority 8: Exit Habits back to Tools Hub
        if (currentToolDestination == ToolScreenDestination.HABITS) {
            currentToolDestination = null
            return true
        }

        // Priority 9: Exit Tools Hub back to Home (Matrix)
        if (currentNavDestination == NavDestination.Tools && currentToolDestination == null) {
            currentNavDestination = NavDestination.Home
            return true
        }

        // Priority 10: Root Home (Matrix) exit behavior: require double-tap within 2 seconds
        if (currentNavDestination == NavDestination.Home) {
            val now = currentTimeMillis()
            if (lastBackPressTimestamp > 0L && (now - lastBackPressTimestamp < 2000L)) {
                onExit()
                return true
            } else {
                lastBackPressTimestamp = now
                coroutineScope.launch {
                    scaffoldState.snackbarHostState.showSnackbar(
                        message = "Press back again to exit",
                        duration = SnackbarDuration.Short
                    )
                }
                return true
            }
        }

        return false
    }

    // System Back Gesture & Predictive Back Handler (Android & Multiplatform)
    YieldZeroBackHandler(enabled = true) {
        handleBackNavigation()
    }

    // App-level Controller Wireup (Global Keyboard Navigation, Enter Routing & Event Integration)
    val activeController = desktopController ?: remember { DesktopAppController() }
    val hasGlobalModal = (selectedTaskForDetails != null || isQuickAddOpen || isSettingsOpen)
    val windowInfo = LocalWindowInfo.current

    LaunchedEffect(windowInfo.isWindowFocused) {
        if (!windowInfo.isWindowFocused) {
            activeController.resetEnterKeyState()
        }
    }

    SideEffect {
        activeController.isCalendarActive = (currentNavDestination == NavDestination.Tools && currentToolDestination == ToolScreenDestination.CALENDAR)
        activeController.isTimerActive = (currentNavDestination == NavDestination.Tools && currentToolDestination == ToolScreenDestination.TIMER)
        activeController.isStopwatchActive = (currentNavDestination == NavDestination.Tools && currentToolDestination == ToolScreenDestination.STOPWATCH)
        activeController.isModalActive = hasGlobalModal
        if (activeController.isModalActive) {
            activeController.resetEnterKeyState()
        }
        activeController.openQuickAdd = { isQuickAddOpen = true }
        activeController.dismissActiveModal = {
            handleBackNavigation()
        }
        activeController.navigateToHome = {
            currentNavDestination = NavDestination.Home
        }
        activeController.navigateToTools = {
            currentNavDestination = NavDestination.Tools
            currentToolDestination = null
        }
        activeController.navigateToCalendar = {
            currentNavDestination = NavDestination.Tools
            currentToolDestination = ToolScreenDestination.CALENDAR
        }
        activeController.navigateToTimer = {
            currentNavDestination = NavDestination.Tools
            currentToolDestination = ToolScreenDestination.TIMER
        }
        activeController.navigateToStopwatch = {
            currentNavDestination = NavDestination.Tools
            currentToolDestination = ToolScreenDestination.STOPWATCH
        }
        activeController.navigateToHabits = {
            currentNavDestination = NavDestination.Tools
            currentToolDestination = ToolScreenDestination.HABITS
        }
        activeController.openSettings = {
            isSettingsOpen = true
        }
    }

    // -------------------------------------------------------------------------
    // Action Handlers (Wired to SQLite Persistent Storage)
    // -------------------------------------------------------------------------
    fun toggleTaskComplete(task: Task) {
        val newStatus = !task.isCompleted
        if (dbService != null) {
            dbService.toggleTaskComplete(task, newStatus)
        } else {
            inMemoryTasks = TaskOrdering.sortTasks(
                inMemoryTasks.map {
                    if (it.id == task.id) {
                        val updatedSubtasks = if (newStatus) {
                            it.subtasks.map { sub -> sub.copy(isCompleted = true, wasCompletedBeforeParent = sub.isCompleted) }
                        } else {
                            it.subtasks.map { sub -> sub.copy(isCompleted = sub.wasCompletedBeforeParent, wasCompletedBeforeParent = false) }
                        }
                        it.copy(isCompleted = newStatus, subtasks = updatedSubtasks)
                    } else it
                }
            )
        }
    }

    fun updateTask(updated: Task) {
        if (dbService != null) {
            dbService.updateTask(updated)
        } else {
            inMemoryTasks = TaskOrdering.sortTasks(
                inMemoryTasks.map {
                    if (it.id == updated.id) updated else it
                }
            )
        }
    }

    fun deleteTask(task: Task) {
        undoStack.add(task)
        if (dbService != null) {
            dbService.deleteTask(task.id)
        } else {
            inMemoryTasks = inMemoryTasks.filter { it.id != task.id }
        }
        coroutineScope.launch {
            val titlePreview = if (task.title.length > 24) "${task.title.take(24)}..." else task.title
            val result = scaffoldState.snackbarHostState.showSnackbar(
                message = "\"$titlePreview\" deleted",
                actionLabel = "Undo",
                duration = SnackbarDuration.Short
            )
            if (result == SnackbarResult.ActionPerformed) {
                if (undoStack.isNotEmpty()) {
                    val restored = undoStack.removeLast()
                    if (dbService != null) {
                        dbService.restoreTask(restored)
                    } else {
                        inMemoryTasks = TaskOrdering.sortTasks(listOf(restored) + inMemoryTasks.filter { it.id != restored.id })
                    }
                }
            } else {
                undoStack.remove(task)
            }
        }
    }

    fun moveQuadrant(task: Task, targetQuadrant: Quadrant) {
        if (dbService != null) {
            dbService.moveQuadrant(task.id, targetQuadrant)
        } else {
            inMemoryTasks = TaskOrdering.sortTasks(
                inMemoryTasks.map {
                    if (it.id == task.id) it.copy(quadrant = targetQuadrant) else it
                }
            )
        }
    }

    fun promoteSubtaskToTask(subtask: Subtask, targetQuadrant: Quadrant) {
        if (dbService != null) {
            dbService.promoteSubtaskToTask(subtask, targetQuadrant)
        } else {
            val newPromotedTask = Task(
                id = "t_promoted_${currentTimeMillis()}_${++inMemoryTaskSeq}",
                title = subtask.title,
                description = "",
                quadrant = targetQuadrant,
                isCompleted = false,
                createdAt = currentTimeMillis()
            )
            inMemoryTasks = TaskOrdering.sortTasks(listOf(newPromotedTask) + inMemoryTasks)
        }
        coroutineScope.launch {
            scaffoldState.snackbarHostState.showSnackbar("Subtask promoted to Quadrant ${targetQuadrant.roman}")
        }
    }

    fun toggleHabitToday(habit: com.yieldzero.prototype.model.Habit) {
        if (dbService != null) {
            dbService.toggleHabitToday(habit)
        } else {
            inMemoryHabits = inMemoryHabits.map {
                if (it.id == habit.id) {
                    val newStatus = !it.isCompletedToday
                    val newStreak = if (newStatus) it.currentStreak + 1 else maxOf(0, it.currentStreak - 1)
                    it.copy(isCompletedToday = newStatus, currentStreak = newStreak)
                } else it
            }
        }
    }

    CompositionLocalProvider(LocalAppSettings provides settingsState) {
    YieldZeroTheme {
        val colors = YieldZeroTheme.colors
        Box(
            modifier = Modifier
                .fillMaxSize()
                .onPreviewKeyEvent { keyEvent ->
                    activeController.handleComposeKeyEventForPrimaryAction(keyEvent)
                }
        ) {
        Scaffold(
            scaffoldState = scaffoldState,
            backgroundColor = colors.background,
            bottomBar = {
                if (!isQuickAddOpen && selectedTaskForDetails == null) {
                    YieldZeroNavigationBar(
                        currentDestination = currentNavDestination,
                        onDestinationSelected = { destination ->
                            currentNavDestination = destination
                            if (destination == NavDestination.Tools) {
                                currentToolDestination = null // Reset tool drill-down to main grid
                            }
                        },
                        homeIcon = YieldZeroIconVectors.NavHomeMatrix,
                        toolsIcon = YieldZeroIconVectors.NavTools
                    )
                }
            },
            snackbarHost = { hostState ->
                SnackbarHost(
                    hostState = hostState,
                    snackbar = { data ->
                        Snackbar(
                            snackbarData = data,
                            backgroundColor = colors.surface3,
                            contentColor = colors.textPrimary,
                            actionColor = colors.accent,
                            shape = YieldZeroTheme.shapes.small,
                            modifier = Modifier.padding(
                                horizontal = YieldZeroTheme.spacing.space4,
                                vertical = YieldZeroTheme.spacing.space3
                            )
                        )
                    }
                )
            }
        ) { paddingValues ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
                    .yieldZeroStatusBarPadding()
                    .background(colors.background)
            ) {
                when (currentNavDestination) {
                    NavDestination.Home -> {
                        MatrixScreen(
                            tasks = tasks,
                            showCompleted = showCompleted,
                            onToggleShowCompleted = { showCompleted = !showCompleted },
                            onToggleTaskComplete = { toggleTaskComplete(it) },
                            onTaskClick = { openTaskDetails(it) },
                            onMoveQuadrant = { task, q -> moveQuadrant(task, q) },
                            onOpenQuickAdd = { isQuickAddOpen = true },
                            onOpenSettings = { isSettingsOpen = true }
                        )
                    }

                    NavDestination.Tools -> {
                        when (currentToolDestination) {
                            null -> {
                                ToolsScreen(
                                    onSelectTool = { tool -> currentToolDestination = tool },
                                    onOpenSettings = { isSettingsOpen = true }
                                )
                            }
                            ToolScreenDestination.CALENDAR -> {
                                CalendarScreen(
                                    calendarDayEntries = calendarEntries,
                                    tasks = tasks,
                                    onBack = { currentToolDestination = null },
                                    onToggleTaskComplete = { toggleTaskComplete(it) },
                                    onTaskClick = { openTaskDetails(it) },
                                    onAddTaskForDate = { _ ->
                                        isQuickAddOpen = true
                                    },
                                    onSetDayEntry = { date, isHoliday, mood ->
                                        dbService?.setCalendarDayEntry(date, isHoliday, mood)
                                    },
                                    desktopController = activeController
                                )
                            }
                            ToolScreenDestination.TIMER -> {
                                TimerScreen(
                                    onBack = { currentToolDestination = null },
                                    desktopController = activeController,
                                    isGlobalModalOpen = hasGlobalModal
                                )
                            }
                            ToolScreenDestination.STOPWATCH -> {
                                StopwatchScreen(
                                    onBack = { currentToolDestination = null },
                                    desktopController = activeController,
                                    isGlobalModalOpen = hasGlobalModal
                                )
                            }
                            ToolScreenDestination.HABITS -> {
                                val initialSelectedHabitDate = remember(dbService) {
                                    dbService?.getSelectedHabitDate()
                                }
                                HabitsScreen(
                                    habits = habits,
                                    initialCompletions = persistedHabitCompletions,
                                    initialSelectedDateStr = initialSelectedHabitDate,
                                    onSelectedDateChange = { newDate ->
                                        dbService?.setSelectedHabitDate(newDate)
                                    },
                                    onToggleHabitToday = { toggleHabitToday(it) },
                                    onToggleHabitForDate = { habit, dateStr, isCompleted ->
                                        if (dbService != null) {
                                            dbService.toggleHabitCompletionForDate(habit.id, dateStr, isCompleted)
                                        }
                                    },
                                    onAddHabit = { title ->
                                        dbService?.createHabit(title)
                                    },
                                    onDeleteHabit = { habit ->
                                        dbService?.deleteHabit(habit.id)
                                    },
                                    onBack = { currentToolDestination = null }
                                )
                            }
                        }
                    }
                }
            }
        }

        // Modal Task Details Bottom Sheet (Smooth slide-in/slide-out with scrim fade - Phase 9 Motion)
        YieldZeroModalBottomSheet(
            visible = selectedTaskForDetails != null,
            onDismiss = { selectedTaskForDetails = null }
        ) {
            displayedTaskForDetails?.let { task ->
                key(task.id, taskSheetSessionId) {
                    Column(
                        modifier = Modifier.yieldZeroModalInsets()
                    ) {
                        TaskDetailsSheet(
                            task = task,
                            onDismiss = { selectedTaskForDetails = null },
                            onUpdateTask = { updated ->
                                updateTask(updated)
                                if (selectedTaskForDetails?.id == updated.id) {
                                    selectedTaskForDetails = updated
                                    displayedTaskForDetails = updated
                                }
                            },
                            onDeleteTask = { deleted ->
                                deleteTask(deleted)
                                selectedTaskForDetails = null
                            },
                            onPromoteSubtask = { sub, q ->
                                promoteSubtaskToTask(sub, q)
                            },
                            desktopController = activeController
                        )
                    }
                }
            }
        }

        // Modal Quick Add Sheet (Smooth slide/scale entry with scrim fade - Phase 9 Motion)
        val motion = YieldZeroTheme.motion
        AnimatedVisibility(
            visible = isQuickAddOpen,
            enter = fadeIn(animationSpec = motion.scrimFadeInSpec),
            exit = fadeOut(animationSpec = motion.scrimFadeOutSpec)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(colors.background.copy(alpha = 0.65f))
                    .clickable { isQuickAddOpen = false }
            ) {
                QuickAddSheet(
                    onDismiss = { isQuickAddOpen = false },
                    onAddTask = { title, desc, q ->
                        if (dbService != null) {
                            dbService.createTask(title = title, description = desc, quadrant = q)
                        } else {
                            val t = Task(
                                id = "t_${currentTimeMillis()}_${++inMemoryTaskSeq}",
                                title = title,
                                description = desc,
                                quadrant = q,
                                isCompleted = false,
                                createdAt = currentTimeMillis()
                            )
                            inMemoryTasks = TaskOrdering.sortTasks(listOf(t) + inMemoryTasks)
                        }
                        isQuickAddOpen = false
                    }
                )
            }
        }

        // Settings Dialog
        if (isSettingsOpen) {
            val syncStatus by (syncCoordinator?.syncStatus?.collectAsState() ?: remember { mutableStateOf("Not paired") })
            val lastSyncTimeText by (syncCoordinator?.lastSyncTimeText?.collectAsState() ?: remember { mutableStateOf<String?>(null) })
            val relayUrl by (syncCoordinator?.relayUrl?.collectAsState() ?: remember { mutableStateOf("") })
            val pairedDevices = remember(isSettingsOpen) {
                dbService?.getPairedDeviceNames() ?: emptyList()
            }
            val pairedDeviceItems = remember(isSettingsOpen, syncStatus) {
                syncCoordinator?.getPairedDeviceItems() ?: emptyList()
            }
            SettingsDialog(
                onDismiss = { isSettingsOpen = false },
                pairedDevices = pairedDevices,
                pairedDeviceItems = pairedDeviceItems,
                syncStatus = syncStatus,
                lastSyncTimeText = lastSyncTimeText,
                relayUrl = relayUrl,
                onRelayUrlChange = { newUrl -> syncCoordinator?.setRelayUrl(newUrl) },
                onUnpairDevice = { peerId -> syncCoordinator?.unpairDevice(peerId) },
                sessionManager = syncCoordinator?.sessionManager,
                backupRestoreService = backupRestoreService,
                settingsState = settingsState,
                onTimeFormatChange = { format ->
                    if (dbService != null) {
                        dbService.setTimeFormatPreference(format)
                    } else {
                        FallbackAppSettingsStore.setTimeFormat(format)
                    }
                },
                onFirstDayOfWeekChange = { dow ->
                    if (dbService != null) {
                        dbService.setFirstDayOfWeek(dow)
                    } else {
                        FallbackAppSettingsStore.setFirstDayOfWeek(dow)
                    }
                },
                onTriggerBackup = {
                    coroutineScope.launch {
                        scaffoldState.snackbarHostState.showSnackbar("Backup saved")
                    }
                },
                onTriggerRestore = {
                    coroutineScope.launch {
                        scaffoldState.snackbarHostState.showSnackbar("Backup restored")
                    }
                },
                onTriggerSync = {
                    syncCoordinator?.triggerSync()
                    coroutineScope.launch {
                        scaffoldState.snackbarHostState.showSnackbar("Sync triggered")
                    }
                }
            )
        }
        }
    }
    }
}
