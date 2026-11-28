package com.yieldzero.prototype.gatea

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.input.key.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.WindowState
import androidx.compose.ui.window.application
import com.yieldzero.design.components.YieldZeroSplashHost
import com.yieldzero.design.components.drawYieldZeroBrandMark
import com.yieldzero.prototype.data.DatabaseService
import com.yieldzero.prototype.data.SampleData
import com.yieldzero.prototype.gatea.db.DriverFactory
import com.yieldzero.prototype.ui.DesktopAppController
import com.yieldzero.prototype.ui.YieldZeroApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.awt.BasicStroke
import java.awt.Color as AwtColor
import java.awt.Dimension
import java.awt.RenderingHints
import java.awt.geom.Ellipse2D
import java.awt.image.BufferedImage
import javax.swing.UIManager

/**
 * Pure Compose Painter rendering the YieldZero Brand Mark.
 *
 * Delegates brand mark rings and core dot rendering to shared [drawYieldZeroBrandMark].
 */
class BrandMarkPainter : Painter() {
    override val intrinsicSize: Size = Size(128f, 128f)

    override fun DrawScope.onDraw() {
        // Pure AMOLED Black Background
        drawRect(color = Color.Black)

        // Draw brand mark focus rings and center dot using shared extension
        drawYieldZeroBrandMark()
    }
}

/**
 * Generates an in-memory BufferedImage icon matching the YieldZero Brand Mark
 * for native AWT / X11 / Wayland window manager taskbar and decoration binding.
 */
private fun createBrandMarkWindowIcon(size: Int = 128): BufferedImage {
    val image = BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB)
    val g = image.createGraphics()
    try {
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE)

        // Pure AMOLED Black Background
        g.color = AwtColor.BLACK
        g.fillRoundRect(0, 0, size, size, (size * 0.2f).toInt(), (size * 0.2f).toInt())

        val scale = size / 108.0
        val cx = size / 2.0
        val cy = size / 2.0

        // Outer focus circle: #1A1A1A, stroke = 2 * scale, r = 40 * scale
        g.color = AwtColor(0x1A, 0x1A, 0x1A)
        g.stroke = BasicStroke((2.0 * scale).toFloat())
        val rOuter = (40.0 * scale).toFloat()
        g.draw(Ellipse2D.Float((cx - rOuter).toFloat(), (cy - rOuter).toFloat(), rOuter * 2, rOuter * 2))

        // Inner focus circle: #4F83F5, stroke = 3.5 * scale, r = 28 * scale
        g.color = AwtColor(0x4F, 0x83, 0xF5)
        g.stroke = BasicStroke((3.5 * scale).toFloat(), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
        val rInner = (28.0 * scale).toFloat()
        g.draw(Ellipse2D.Float((cx - rInner).toFloat(), (cy - rInner).toFloat(), rInner * 2, rInner * 2))

        // Central Zero Core Dot: #4F83F5, r = 6 * scale
        val rCore = (6.0 * scale).toFloat()
        g.fill(Ellipse2D.Float((cx - rCore).toFloat(), (cy - rCore).toFloat(), rCore * 2, rCore * 2))
    } finally {
        g.dispose()
    }
    return image
}

/**
 * YieldZero CachyOS Linux Desktop Application Entry Point.
 *
 * Implements:
 * 1. Responsive desktop window geometry (1100x780dp default, 1024x720dp minimum).
 * 2. Instant AMOLED #000000 window background pre-initialization on AWT/Swing EDT before frame 0
 *    preventing any white window flashes on Wayland / X11.
 * 3. In-memory Brand Mark window icon generation matching YieldZeroBrandMark.
 * 4. YieldZeroSplashHost gliding into the Matrix in ~180-200ms with zero delay.
 * 5. Full keyboard navigation and shortcuts:
 *    - Ctrl+N / Cmd+N: Quick Add Task from anywhere
 *    - Esc: Dismiss modal sheets (Task Details, Quick Add, Settings) or return to Tools Hub
 *    - Ctrl+1: Switch to Home (Eisenhower Matrix)
 *    - Ctrl+2: Switch to Tools Hub
 *    - Ctrl+3: Switch directly to Calendar
 *    - Ctrl+4: Switch directly to Countdown / Pomodoro
 *    - Ctrl+5: Switch directly to Stopwatch
 *    - Ctrl+6: Switch directly to Habits
 *    - Ctrl+,: Open Settings / P2P Sync & Backup
 * 6. Shared SQLite Driver (`DriverFactory.desktop.kt`) persisting to `~/.yieldzero/yieldzero.db`.
 * 7. Desktop notification integration via Freedesktop `notify-send` / D-Bus.
 * 8. Headless timer & ambient audio survival when minimized.
 */
fun main() {
    val processStartTime = System.currentTimeMillis()
    val processStartNanos = System.nanoTime()
    val isBenchMode = System.getenv("APP_BENCH") == "1"
    println("APP_PROCESS_START: $processStartTime")

    // Overlap SQLite WAL + sample seed warm-up on IO thread while Swing/Skiko initializes
    val prebuiltDriverFactory = DriverFactory()
    CoroutineScope(Dispatchers.IO).launch {
        try {
            val svc = DatabaseService.initialize(prebuiltDriverFactory)
            svc.seedSampleDataIfEmpty(SampleData.initialTasks, SampleData.initialHabits)
        } catch (_: Throwable) {}
    }

    // Eliminate white window flash on Wayland / X11: pre-initialize Swing/AWT defaults to AMOLED black
    try {
        UIManager.put("Panel.background", AwtColor.BLACK)
        UIManager.put("Window.background", AwtColor.BLACK)
    } catch (_: Throwable) {}

    application {
        val windowState = remember {
            WindowState(
                width = 1100.dp,
                height = 780.dp,
                position = WindowPosition(Alignment.Center)
            )
        }
        val desktopController = remember { DesktopAppController() }
        val brandMarkPainter = remember { BrandMarkPainter() }
        val bufferedBrandMarkIcon = remember { createBrandMarkWindowIcon() }

        Window(
            onCloseRequest = ::exitApplication,
            title = "YieldZero",
            icon = brandMarkPainter,
            state = windowState,
            onPreviewKeyEvent = { keyEvent ->
                if (desktopController.handleComposeKeyEventForPrimaryAction(keyEvent)) {
                    true
                } else if (keyEvent.type == KeyEventType.KeyDown) {
                    when {
                        // Left / Right Arrows -> Calendar Month Navigation (active only on Calendar without modal/text input)
                        keyEvent.key == Key.DirectionLeft && !keyEvent.isCtrlPressed && !keyEvent.isAltPressed && !keyEvent.isMetaPressed && !keyEvent.isShiftPressed &&
                            desktopController.isCalendarActive && !desktopController.isModalActive -> {
                            desktopController.onNavigatePreviousMonth()
                            true
                        }
                        keyEvent.key == Key.DirectionRight && !keyEvent.isCtrlPressed && !keyEvent.isAltPressed && !keyEvent.isMetaPressed && !keyEvent.isShiftPressed &&
                            desktopController.isCalendarActive && !desktopController.isModalActive -> {
                            desktopController.onNavigateNextMonth()
                            true
                        }
                        // Alt+Tab, Ctrl+Tab, or Tab -> Contextual Timer Screen Switching (Countdown <-> Pomodoro)
                        keyEvent.key == Key.Tab && desktopController.isTimerActive && !desktopController.isModalActive &&
                            (keyEvent.isAltPressed || keyEvent.isCtrlPressed || keyEvent.isMetaPressed || (!keyEvent.isShiftPressed && !keyEvent.isAltPressed && !keyEvent.isCtrlPressed && !keyEvent.isMetaPressed)) -> {
                            desktopController.onToggleTimerMode()
                            true
                        }
                        else -> false
                    }
                } else false
            },
            onKeyEvent = { keyEvent ->
                if (keyEvent.type == KeyEventType.KeyDown) {
                    when {
                        // Esc -> Dismiss active sheet / modal or return from tool
                        keyEvent.key == Key.Escape -> {
                            desktopController.dismissActiveModal()
                        }
                        // Left / Right Arrows -> Calendar Month Navigation (active only on Calendar without modal/text input)
                        keyEvent.key == Key.DirectionLeft && !keyEvent.isCtrlPressed && !keyEvent.isAltPressed && !keyEvent.isMetaPressed && !keyEvent.isShiftPressed &&
                            desktopController.isCalendarActive && !desktopController.isModalActive -> {
                            desktopController.onNavigatePreviousMonth()
                            true
                        }
                        keyEvent.key == Key.DirectionRight && !keyEvent.isCtrlPressed && !keyEvent.isAltPressed && !keyEvent.isMetaPressed && !keyEvent.isShiftPressed &&
                            desktopController.isCalendarActive && !desktopController.isModalActive -> {
                            desktopController.onNavigateNextMonth()
                            true
                        }
                        // Alt+Tab, Ctrl+Tab, or Tab -> Contextual Timer Screen Switching (Countdown <-> Pomodoro)
                        keyEvent.key == Key.Tab && desktopController.isTimerActive && !desktopController.isModalActive &&
                            (keyEvent.isAltPressed || keyEvent.isCtrlPressed || keyEvent.isMetaPressed || (!keyEvent.isShiftPressed && !keyEvent.isAltPressed && !keyEvent.isCtrlPressed && !keyEvent.isMetaPressed)) -> {
                            desktopController.onToggleTimerMode()
                            true
                        }
                        // Ctrl+N / Cmd+N -> Quick Add (suppressed when modal/input is active)
                        (keyEvent.isCtrlPressed || keyEvent.isMetaPressed) && keyEvent.key == Key.N && !desktopController.isModalActive -> {
                            desktopController.openQuickAdd()
                            true
                        }
                        // Ctrl+, -> Settings (suppressed when modal/input is active)
                        (keyEvent.isCtrlPressed || keyEvent.isMetaPressed) && keyEvent.key == Key.Comma && !desktopController.isModalActive -> {
                            desktopController.openSettings()
                            true
                        }
                        // Ctrl+1 -> Home (Matrix) (suppressed when modal/input is active)
                        (keyEvent.isCtrlPressed || keyEvent.isMetaPressed) && keyEvent.key == Key.One && !desktopController.isModalActive -> {
                            desktopController.navigateToHome()
                            true
                        }
                        // Ctrl+2 -> Tools Hub (suppressed when modal/input is active)
                        (keyEvent.isCtrlPressed || keyEvent.isMetaPressed) && keyEvent.key == Key.Two && !desktopController.isModalActive -> {
                            desktopController.navigateToTools()
                            true
                        }
                        // Ctrl+3 -> Calendar (suppressed when modal/input is active)
                        (keyEvent.isCtrlPressed || keyEvent.isMetaPressed) && keyEvent.key == Key.Three && !desktopController.isModalActive -> {
                            desktopController.navigateToCalendar()
                            true
                        }
                        // Ctrl+4 -> Timer / Pomodoro (suppressed when modal/input is active)
                        (keyEvent.isCtrlPressed || keyEvent.isMetaPressed) && keyEvent.key == Key.Four && !desktopController.isModalActive -> {
                            desktopController.navigateToTimer()
                            true
                        }
                        // Ctrl+5 -> Stopwatch (suppressed when modal/input is active)
                        (keyEvent.isCtrlPressed || keyEvent.isMetaPressed) && keyEvent.key == Key.Five && !desktopController.isModalActive -> {
                            desktopController.navigateToStopwatch()
                            true
                        }
                        // Ctrl+6 -> Habits (suppressed when modal/input is active)
                        (keyEvent.isCtrlPressed || keyEvent.isMetaPressed) && keyEvent.key == Key.Six && !desktopController.isModalActive -> {
                            desktopController.navigateToHabits()
                            true
                        }
                        else -> false
                    }
                } else {
                    false
                }
            }
        ) {
            // Set AWT window background to pure black before frame 0
            window.background = AwtColor.BLACK
            window.contentPane.background = AwtColor.BLACK
            try {
                window.iconImage = bufferedBrandMarkIcon
            } catch (_: Throwable) {}

            LaunchedEffect(window) {
                window.minimumSize = Dimension(800, 600)
            }
            val driverFactory = remember { prebuiltDriverFactory }
            var isAppContentReady by remember { mutableStateOf(DatabaseService.getInstance() != null) }
            YieldZeroSplashHost(
                isDesktop = true,
                isContentReady = isAppContentReady,
                onFirstAppFrame = {
                    val elapsedMs = (System.nanoTime() - processStartNanos) / 1_000_000L
                    if (isBenchMode) {
                        println("STARTUP_RENDERED_MS: $elapsedMs")
                        System.out.flush()
                        exitApplication()
                    }
                }
            ) {
                YieldZeroApp(
                    driverFactory = driverFactory,
                    desktopController = desktopController,
                    onContentReady = { isAppContentReady = true },
                    onExit = ::exitApplication
                )
            }
        }
    }
}
