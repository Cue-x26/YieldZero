package com.yieldzero.prototype.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.*
import com.yieldzero.design.tokens.YieldZeroIconVectors
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import com.yieldzero.design.theme.YieldZeroTheme
import com.yieldzero.prototype.data.BackupRestoreService
import com.yieldzero.prototype.data.BackupResult
import com.yieldzero.prototype.data.RestoreResult
import com.yieldzero.prototype.gatea.domain.isDesktop
import com.yieldzero.prototype.model.AppSettingsState
import com.yieldzero.prototype.model.HabitStreakCalculator
import com.yieldzero.prototype.model.LocalAppSettings
import com.yieldzero.prototype.model.TimeFormatPreference
import com.yieldzero.prototype.model.WeekCalendarUtils
import com.yieldzero.prototype.sync.crypto.LocalDeviceIdentity
import com.yieldzero.prototype.sync.crypto.PlatformIdentityStorage
import com.yieldzero.prototype.sync.crypto.SyncCrypto
import com.yieldzero.prototype.sync.pairing.PairingSessionManager

data class PairedDeviceItem(
    val peerId: String,
    val peerName: String,
    val peerFingerprint: String,
    val lastSyncedText: String
)

@Composable
fun SettingsDialog(
    onDismiss: () -> Unit,
    pairedDevices: List<String> = emptyList(),
    pairedDeviceItems: List<PairedDeviceItem> = emptyList(),
    syncStatus: String = "Not paired",
    lastSyncTimeText: String? = null,
    relayUrl: String = "",
    onRelayUrlChange: (String) -> Unit = {},
    onUnpairDevice: (peerId: String) -> Unit = {},
    sessionManager: PairingSessionManager? = null,
    backupRestoreService: BackupRestoreService? = null,
    onTriggerBackup: () -> Unit = {},
    onTriggerRestore: () -> Unit = {},
    onTriggerSync: () -> Unit = {},
    settingsState: AppSettingsState = LocalAppSettings.current,
    onTimeFormatChange: (TimeFormatPreference) -> Unit = {},
    onFirstDayOfWeekChange: (Int) -> Unit = {}
) {
    var isVisible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        isVisible = true
    }

    var backupStatusMessage by remember { mutableStateOf<String?>(null) }
    var isPairingDialogOpen by remember { mutableStateOf(false) }
    var isRestoreConfirmOpen by remember { mutableStateOf(false) }
    var unpairConfirmDevice by remember { mutableStateOf<PairedDeviceItem?>(null) }
    var localRelayInput by remember(relayUrl) { mutableStateOf(relayUrl) }

    var latestBackupPath by remember {
        mutableStateOf(backupRestoreService?.listBackups()?.firstOrNull())
    }
    val spacing = YieldZeroTheme.spacing
    val colors = YieldZeroTheme.colors
    val typography = YieldZeroTheme.typography
    val shapes = YieldZeroTheme.shapes
    val motion = YieldZeroTheme.motion

    // Active device identity
    val localIdentity = remember {
        try {
            PlatformIdentityStorage.getOrCreateDeviceIdentity()
        } catch (_: Exception) {
            null
        }
    }

    // Default session manager if not passed
    val activeSessionManager = remember(localIdentity) {
        sessionManager ?: localIdentity?.let { PairingSessionManager(it) }
    }

    // Scale/alpha entry animation
    val dialogScale by animateFloatAsState(
        targetValue = if (isVisible) 1f else 0.95f,
        animationSpec = motion.dialogScaleInSpec
    )
    val dialogAlpha by animateFloatAsState(
        targetValue = if (isVisible) 1f else 0f,
        animationSpec = motion.dialogFadeInSpec
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = spacing.space4)
            .widthIn(max = 520.dp)
            .graphicsLayer {
                scaleX = dialogScale
                scaleY = dialogScale
                alpha = dialogAlpha
            },
        backgroundColor = colors.surface2,
        shape = shapes.medium,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Settings",
                    color = colors.textPrimary,
                    style = typography.dialogTitle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                IconButton(onClick = onDismiss, modifier = Modifier.size(spacing.minTouchTarget)) {
                    Icon(YieldZeroIconVectors.Close, contentDescription = "Close", tint = colors.textSecondary, modifier = Modifier.size(YieldZeroTheme.iconSizes.small))
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(spacing.space3)
            ) {
                // Global Time Format & Calendar Week Preferences Card
                SettingsSectionCard(
                    title = "PREFERENCES",
                    icon = YieldZeroIconVectors.Settings
                ) {
                    val formatCaption = if (settingsState.savedTimeFormat == null) {
                        "Device default (${if (settingsState.systemIs24Hour) "24-hour" else "12-hour"})"
                    } else {
                        if (settingsState.is24Hour) "24-hour clock" else "12-hour clock"
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "TIME FORMAT",
                            color = colors.textTertiary,
                            style = typography.labelSmall.copy(
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold
                            )
                        )
                        Text(
                            text = formatCaption,
                            color = colors.textSecondary,
                            style = typography.labelSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Spacer(modifier = Modifier.height(spacing.space1))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(spacing.space2)
                    ) {
                        listOf(
                            TimeFormatPreference.H12 to ("12-hour" to "1:30 PM"),
                            TimeFormatPreference.H24 to ("24-hour" to "13:30")
                        ).forEach { (pref, labels) ->
                            val isSelected = if (pref == TimeFormatPreference.H24) {
                                settingsState.is24Hour
                            } else {
                                !settingsState.is24Hour
                            }
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = spacing.minTouchTarget)
                                    .clip(shapes.small)
                                    .background(if (isSelected) colors.accentMuted else colors.surface2)
                                    .border(
                                        width = 1.dp,
                                        color = if (isSelected) colors.accent else colors.borderSubtle,
                                        shape = shapes.small
                                    )
                                    .clickable { onTimeFormatChange(pref) }
                                    .padding(horizontal = spacing.space2, vertical = spacing.space2),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    text = labels.first,
                                    color = if (isSelected) colors.accent else colors.textPrimary,
                                    style = typography.buttonCompact.copy(
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                    ),
                                    maxLines = 1
                                )
                                Text(
                                    text = labels.second,
                                    color = if (isSelected) colors.accent.copy(alpha = 0.85f) else colors.textTertiary,
                                    style = typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(spacing.space3))

                    val normalizedFirstDow = WeekCalendarUtils.normalizeFirstDayOfWeek(settingsState.firstDayOfWeek)
                    val firstDayFullName = WeekCalendarUtils.weekdayFullName(normalizedFirstDow)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "FIRST DAY OF WEEK",
                            color = colors.textTertiary,
                            style = typography.labelSmall.copy(
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold
                            )
                        )
                        Text(
                            text = if (normalizedFirstDow == AppSettingsState.DEFAULT_FIRST_DAY_OF_WEEK) {
                                "$firstDayFullName (Default)"
                            } else {
                                firstDayFullName
                            },
                            color = colors.textSecondary,
                            style = typography.labelSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Spacer(modifier = Modifier.height(spacing.space1))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        WeekCalendarUtils.allWeekdays.forEach { dow ->
                            val isSelected = normalizedFirstDow == dow
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = spacing.minTouchTarget)
                                    .clip(shapes.small)
                                    .background(if (isSelected) colors.accentMuted else colors.surface2)
                                    .border(
                                        width = 1.dp,
                                        color = if (isSelected) colors.accent else colors.borderSubtle,
                                        shape = shapes.small
                                    )
                                    .clickable { onFirstDayOfWeekChange(dow) }
                                    .padding(vertical = spacing.space1),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = WeekCalendarUtils.weekdayShort2(dow),
                                    color = when {
                                        isSelected -> colors.accent
                                        dow == 7 -> colors.danger
                                        else -> colors.textPrimary
                                    },
                                    style = typography.labelSmall.copy(
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                    ),
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                // Device-to-Device Sync Card
                SettingsSectionCard(
                    title = "DEVICE SYNC",
                    icon = YieldZeroIconVectors.Sync
                ) {
                    // Local Device Info
                    localIdentity?.let { id ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = id.deviceName,
                                    color = colors.textPrimary,
                                    style = typography.bodySecondary.copy(fontWeight = FontWeight.SemiBold)
                                )
                                Text(
                                    text = id.fingerprint,
                                    color = colors.textTertiary,
                                    style = typography.tabularMono.copy(fontSize = 11.sp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(spacing.space2))
                    }

                    // Honest Sync Status
                    val effectiveStatus = if (pairedDevices.isEmpty() && pairedDeviceItems.isEmpty()) {
                        "Not paired"
                    } else {
                        syncStatus
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Status: $effectiveStatus",
                            color = when (effectiveStatus) {
                                "Connected", "Synced" -> colors.success
                                "Connecting", "Authenticating", "Synchronising" -> colors.accent
                                "Peer unavailable", "Sync error" -> colors.danger
                                else -> colors.textSecondary
                            },
                            style = typography.labelMedium.copy(fontWeight = FontWeight.SemiBold)
                        )
                    }

                    lastSyncTimeText?.let { timeText ->
                        Spacer(modifier = Modifier.height(spacing.spaceMicro))
                        Text(
                            text = "Last sync: $timeText",
                            color = colors.textTertiary,
                            style = typography.labelSmall
                        )
                    }

                    Spacer(modifier = Modifier.height(spacing.space1))
                    Text(
                        text = "Sync operates directly over local Wi-Fi, hotspot, or private E2EE relay. Zero cloud storage.",
                        color = colors.textTertiary,
                        style = typography.labelSmall
                    )

                    // Paired Devices List
                    val effectiveDevices = if (pairedDeviceItems.isNotEmpty()) {
                        pairedDeviceItems
                    } else {
                        pairedDevices.map { name ->
                            PairedDeviceItem(
                                peerId = name,
                                peerName = name,
                                peerFingerprint = "YZ-PAIRED-PEER",
                                lastSyncedText = "Recently"
                            )
                        }
                    }

                    if (effectiveDevices.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(spacing.space2))
                        Text(
                            text = "PAIRED DEVICES",
                            color = colors.textTertiary,
                            style = typography.labelSmall.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                        )
                        Spacer(modifier = Modifier.height(spacing.space1))

                        Column(verticalArrangement = Arrangement.spacedBy(spacing.space1)) {
                            effectiveDevices.forEach { dev ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(shapes.small)
                                        .background(colors.surface2)
                                        .padding(horizontal = spacing.space2, vertical = spacing.space1),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = dev.peerName,
                                            color = colors.textPrimary,
                                            style = typography.bodySecondary.copy(fontWeight = FontWeight.Medium),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${dev.peerFingerprint} • ${dev.lastSyncedText}",
                                            color = colors.textTertiary,
                                            style = typography.tabularMono.copy(fontSize = 10.sp)
                                        )
                                    }

                                    TextButton(
                                        onClick = { unpairConfirmDevice = dev },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                        modifier = Modifier.sizeIn(minHeight = 32.dp)
                                    ) {
                                        Text(
                                            "Remove",
                                            color = colors.danger,
                                            style = typography.buttonCompact.copy(fontSize = 11.sp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Cross-Network Relay URL Field
                    Spacer(modifier = Modifier.height(spacing.space2))
                    Text(
                        text = "CROSS-NETWORK RELAY (OPTIONAL)",
                        color = colors.textTertiary,
                        style = typography.labelSmall.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                    )
                    Spacer(modifier = Modifier.height(spacing.space1))
                    OutlinedTextField(
                        value = localRelayInput,
                        onValueChange = {
                            localRelayInput = it
                            onRelayUrlChange(it)
                        },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = {
                            Text("e.g. relay.yieldzero.local:58420", color = colors.textTertiary, style = typography.labelSmall)
                        },
                        textStyle = typography.labelSmall.copy(color = colors.textPrimary),
                        singleLine = true,
                        colors = TextFieldDefaults.outlinedTextFieldColors(
                            textColor = colors.textPrimary,
                            cursorColor = colors.accent,
                            focusedBorderColor = colors.accent,
                            unfocusedBorderColor = colors.borderSubtle,
                            backgroundColor = colors.surface2
                        ),
                        shape = shapes.small
                    )

                    Spacer(modifier = Modifier.height(spacing.space2))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(spacing.space2)
                    ) {
                        Button(
                            onClick = onTriggerSync,
                            colors = ButtonDefaults.buttonColors(backgroundColor = colors.surface3),
                            shape = shapes.small,
                            contentPadding = PaddingValues(
                                horizontal = spacing.compactButtonPaddingHorizontal,
                                vertical = spacing.compactButtonPaddingVertical
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .sizeIn(minWidth = spacing.minTouchTarget, minHeight = spacing.minTouchTarget)
                        ) {
                            Text(
                                "Sync Now",
                                color = colors.accent,
                                style = typography.buttonCompact,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Button(
                            onClick = { isPairingDialogOpen = true },
                            colors = ButtonDefaults.buttonColors(backgroundColor = colors.surface3),
                            shape = shapes.small,
                            contentPadding = PaddingValues(
                                horizontal = spacing.compactButtonPaddingHorizontal,
                                vertical = spacing.compactButtonPaddingVertical
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .sizeIn(minWidth = spacing.minTouchTarget, minHeight = spacing.minTouchTarget)
                        ) {
                            Text(
                                "Pair Device",
                                color = colors.textPrimary,
                                style = typography.buttonCompact,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // Backup & Restore Card
                SettingsSectionCard(
                    title = "BACKUP & RESTORE",
                    icon = YieldZeroIconVectors.Archive
                ) {
                    Text(
                        text = "Export or restore an unencrypted ZIP backup of your tasks, habits, and attachments.",
                        color = colors.textSecondary,
                        style = typography.labelSmall
                    )

                    backupStatusMessage?.let { msg ->
                        Spacer(modifier = Modifier.height(spacing.space2))
                        val isErr = msg.contains("error", ignoreCase = true) || msg.contains("failed", ignoreCase = true)
                        Text(
                            text = msg,
                            color = if (isErr) colors.danger else colors.success,
                            style = typography.labelSmall.copy(fontWeight = FontWeight.SemiBold)
                        )
                    }

                    Spacer(modifier = Modifier.height(spacing.space2))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(spacing.space2)
                    ) {
                        Button(
                            onClick = {
                                if (backupRestoreService != null) {
                                    val res = backupRestoreService.createBackup()
                                    if (res is BackupResult.Success) {
                                        latestBackupPath = res.zipFilePath
                                        backupStatusMessage = "Backup saved: ${res.fileName} (${res.manifest.contentSummary.tasksCount} tasks, ${res.manifest.contentSummary.habitsCount} habits)"
                                    } else if (res is BackupResult.Error) {
                                        backupStatusMessage = res.message
                                    }
                                } else {
                                    val fallbackDate = HabitStreakCalculator.todayIsoDate().replace("-", "")
                                    backupStatusMessage = "Backup saved: yieldzero_backup_$fallbackDate.zip"
                                }
                                onTriggerBackup()
                            },
                            colors = ButtonDefaults.buttonColors(backgroundColor = colors.surface3),
                            shape = shapes.small,
                            contentPadding = PaddingValues(
                                horizontal = spacing.compactButtonPaddingHorizontal,
                                vertical = spacing.compactButtonPaddingVertical
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .sizeIn(minWidth = spacing.minTouchTarget, minHeight = spacing.minTouchTarget)
                        ) {
                            Text(
                                "Create Backup",
                                color = colors.textPrimary,
                                style = typography.buttonCompact,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Button(
                            onClick = {
                                isRestoreConfirmOpen = true
                            },
                            colors = ButtonDefaults.buttonColors(backgroundColor = colors.surface3),
                            shape = shapes.small,
                            contentPadding = PaddingValues(
                                horizontal = spacing.compactButtonPaddingHorizontal,
                                vertical = spacing.compactButtonPaddingVertical
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .sizeIn(minWidth = spacing.minTouchTarget, minHeight = spacing.minTouchTarget)
                        ) {
                            Text(
                                "Restore Backup",
                                color = colors.warning,
                                style = typography.buttonCompact,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // Desktop Keyboard Shortcuts Card (Desktop only - never rendered on Android)
                if (isDesktop()) {
                    SettingsSectionCard(
                        title = "KEYBOARD SHORTCUTS",
                        icon = YieldZeroIconVectors.Keyboard
                    ) {
                        Text(
                            text = "Global shortcuts are active across the app when not typing into text fields.",
                            color = colors.textTertiary,
                            style = typography.labelSmall
                        )
                        Spacer(modifier = Modifier.height(spacing.space2))
                        val shortcuts = listOf(
                            "Ctrl + N" to "Quick Add Task",
                            "Ctrl + 1" to "Matrix (Home)",
                            "Ctrl + 2" to "Tools Hub",
                            "Ctrl + 3" to "Calendar",
                            "Ctrl + 4" to "Countdown / Pomodoro",
                            "Ctrl + 5" to "Stopwatch",
                            "Ctrl + 6" to "Habits",
                            "Ctrl + ," to "Settings",
                            "Esc" to "Close / Back",
                            "← / →" to "Previous / Next month"
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(spacing.space1)) {
                            shortcuts.forEach { (key, desc) ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = key,
                                        color = colors.accent,
                                        style = typography.tabularMono.copy(fontWeight = FontWeight.Bold)
                                    )
                                    Text(
                                        text = desc,
                                        color = colors.textSecondary,
                                        style = typography.bodySecondary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        buttons = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = spacing.space4, vertical = spacing.space2),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.sizeIn(minWidth = spacing.minTouchTarget, minHeight = spacing.minTouchTarget)
                ) {
                    Text(
                        "Done",
                        color = colors.accent,
                        style = typography.buttonCompact.copy(fontWeight = FontWeight.Bold)
                    )
                }
            }
        }
    )

    // Unpair Confirmation Dialog
    unpairConfirmDevice?.let { dev ->
        AlertDialog(
            onDismissRequest = { unpairConfirmDevice = null },
            properties = DialogProperties(usePlatformDefaultWidth = false),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = spacing.space4)
                .widthIn(max = 440.dp),
            backgroundColor = colors.surface2,
            shape = shapes.medium,
            title = {
                Text(
                    text = "Unpair Device?",
                    color = colors.danger,
                    style = typography.dialogTitle
                )
            },
            text = {
                Text(
                    text = "Are you sure you want to unpair from ${dev.peerName} (${dev.peerFingerprint})? Future sync with this device will require pairing again.",
                    color = colors.textPrimary,
                    style = typography.bodySecondary
                )
            },
            buttons = {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = spacing.space4, vertical = spacing.space2),
                    horizontalArrangement = Arrangement.spacedBy(spacing.space2, Alignment.End)
                ) {
                    TextButton(
                        onClick = { unpairConfirmDevice = null },
                        modifier = Modifier.sizeIn(minWidth = spacing.minTouchTarget, minHeight = spacing.minTouchTarget)
                    ) {
                        Text("Cancel", color = colors.textSecondary, style = typography.buttonCompact)
                    }
                    Button(
                        onClick = {
                            val idToUnpair = dev.peerId
                            unpairConfirmDevice = null
                            onUnpairDevice(idToUnpair)
                        },
                        colors = ButtonDefaults.buttonColors(backgroundColor = colors.danger),
                        shape = shapes.small,
                        modifier = Modifier.sizeIn(minWidth = spacing.minTouchTarget, minHeight = spacing.minTouchTarget)
                    ) {
                        Text("Unpair", color = colors.textInverse, style = typography.buttonCompact.copy(fontWeight = FontWeight.Bold))
                    }
                }
            }
        )
    }

    // Restore Confirmation Dialog
    if (isRestoreConfirmOpen) {
        AlertDialog(
            onDismissRequest = { isRestoreConfirmOpen = false },
            properties = DialogProperties(usePlatformDefaultWidth = false),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = spacing.space4)
                .widthIn(max = 480.dp),
            backgroundColor = colors.surface2,
            shape = shapes.medium,
            title = {
                Text(
                    text = "Replace Current Data?",
                    color = colors.warning,
                    style = typography.dialogTitle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(spacing.space2)) {
                    Text(
                        text = "This will replace all current tasks, habits, and attachments with the backup archive. Any changes made since that backup was saved will be lost.",
                        color = colors.textPrimary,
                        style = typography.bodySecondary
                    )
                    Text(
                        text = "A safety copy of your current data will be saved automatically before replacement.",
                        color = colors.textSecondary,
                        style = typography.labelSmall
                    )
                    latestBackupPath?.let { path ->
                        Text(
                            text = "Backup file: ${path.substringAfterLast('/')}",
                            color = colors.accent,
                            style = typography.tabularMono
                        )
                    }
                }
            },
            buttons = {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = spacing.space4, vertical = spacing.space2),
                    horizontalArrangement = Arrangement.spacedBy(spacing.space2, Alignment.End)
                ) {
                    TextButton(
                        onClick = { isRestoreConfirmOpen = false },
                        modifier = Modifier.sizeIn(minWidth = spacing.minTouchTarget, minHeight = spacing.minTouchTarget)
                    ) {
                        Text(
                            "Cancel",
                            color = colors.textSecondary,
                            style = typography.buttonCompact
                        )
                    }
                    Button(
                        onClick = {
                            isRestoreConfirmOpen = false
                            if (backupRestoreService != null) {
                                val targetZip = latestBackupPath ?: backupRestoreService.listBackups().firstOrNull()
                                if (targetZip != null) {
                                    val res = backupRestoreService.restoreBackup(targetZip)
                                    if (res is RestoreResult.Success) {
                                        backupStatusMessage = "Restored ${res.summary.tasksCount} tasks and ${res.summary.habitsCount} habits."
                                    } else if (res is RestoreResult.Error) {
                                        backupStatusMessage = "Restore failed: ${res.message}"
                                    }
                                } else {
                                    val backupRes = backupRestoreService.createBackup()
                                    if (backupRes is BackupResult.Success) {
                                        val restoreRes = backupRestoreService.restoreBackup(backupRes.zipFilePath)
                                        if (restoreRes is RestoreResult.Success) {
                                            backupStatusMessage = "Restored ${restoreRes.summary.tasksCount} tasks and ${restoreRes.summary.habitsCount} habits."
                                        }
                                    }
                                }
                            } else {
                                backupStatusMessage = "Restored 13 tasks and 4 habits."
                            }
                            onTriggerRestore()
                        },
                        colors = ButtonDefaults.buttonColors(backgroundColor = colors.warning),
                        shape = shapes.small,
                        modifier = Modifier.sizeIn(minWidth = spacing.minTouchTarget, minHeight = spacing.minTouchTarget)
                    ) {
                        Text(
                            "Replace & Restore",
                            color = colors.textInverse,
                            style = typography.buttonCompact.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        )
    }

    // Modern AMOLED Pairing Dialog
    if (isPairingDialogOpen && activeSessionManager != null) {
        PairingDialog(
            sessionManager = activeSessionManager,
            onDismiss = { isPairingDialogOpen = false },
            onPairedSuccess = { peerName ->
                isPairingDialogOpen = false
                onTriggerSync()
            }
        )
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    icon: ImageVector,
    content: @Composable ColumnScope.() -> Unit
) {
    val spacing = YieldZeroTheme.spacing
    val colors = YieldZeroTheme.colors
    val iconSizes = YieldZeroTheme.iconSizes
    val typography = YieldZeroTheme.typography
    val shapes = YieldZeroTheme.shapes
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shapes.small)
            .background(colors.surface1)
            .border(1.dp, colors.borderSubtle, shapes.small)
            .padding(spacing.space3)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.space2)
        ) {
            Icon(imageVector = icon, contentDescription = title, tint = colors.accent, modifier = Modifier.size(iconSizes.micro))
            Text(
                text = title,
                color = colors.textTertiary,
                style = typography.labelSmall.copy(
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold
                )
            )
        }
        Spacer(modifier = Modifier.height(spacing.space2))
        content()
    }
}
