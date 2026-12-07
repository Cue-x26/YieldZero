package com.yieldzero.prototype

import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.unit.Density
import com.yieldzero.prototype.data.DatabaseService
import com.yieldzero.prototype.gatea.db.AppDatabase
import com.yieldzero.prototype.gatea.db.DriverFactory
import com.yieldzero.prototype.model.Quadrant
import com.yieldzero.prototype.timing.TimerEngine
import com.yieldzero.prototype.ui.DesktopAppController
import com.yieldzero.prototype.ui.YieldZeroApp
import org.jetbrains.skia.EncodedImageFormat
import kotlin.math.roundToInt
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * In-memory render smoke test verifying core screens and modals render non-empty
 * frames across Android phone and Linux desktop viewports without writing files to disk.
 */
@OptIn(ExperimentalComposeUiApi::class)
class CoreScreensRenderSmokeTest {

    private fun resetEngine() {
        TimerEngine.resetStopwatch()
        TimerEngine.resetCountdown()
        TimerEngine.stopPomodoro()
        TimerEngine.selectAmbientSound(null)
    }

    @BeforeTest
    fun setup() = resetEngine()

    @AfterTest
    fun tearDown() = resetEngine()

    private fun renderInMemory(
        widthPx: Int,
        heightPx: Int,
        density: Float,
        pointerType: PointerType,
        verifyBlock: (controller: DesktopAppController, dbService: DatabaseService, pump: (Int) -> Unit, clickPx: (Float, Float) -> Unit) -> Unit
    ) {
        resetEngine()
        val controller = DesktopAppController()
        val driver = DriverFactory().createInMemoryDriver()
        val dbService = DatabaseService(AppDatabase(driver))
        val scene = ImageComposeScene(
            width = widthPx,
            height = heightPx,
            density = Density(density),
            content = {
                YieldZeroApp(
                    driverFactory = null,
                    desktopController = controller,
                    onExit = {},
                    databaseService = dbService
                )
            }
        )
        var frameNs = 0L
        fun pump(frames: Int) {
            repeat(frames) {
                Snapshot.sendApplyNotifications()
                frameNs += 16_000_000L
                scene.render(frameNs)
            }
        }
        fun clickPx(xPx: Float, yPx: Float) {
            val pos = Offset(xPx, yPx)
            scene.sendPointerEvent(
                eventType = PointerEventType.Press,
                position = pos,
                timeMillis = frameNs / 1_000_000L,
                type = pointerType,
                button = PointerButton.Primary
            )
            pump(2)
            scene.sendPointerEvent(
                eventType = PointerEventType.Release,
                position = pos,
                timeMillis = frameNs / 1_000_000L,
                type = pointerType,
                button = PointerButton.Primary
            )
        }
        try {
            pump(4)
            verifyBlock(controller, dbService, ::pump, ::clickPx)
            Snapshot.sendApplyNotifications()
            frameNs += 16_000_000L
            val image = scene.render(frameNs)
            val pngBytes = image.encodeToData(EncodedImageFormat.PNG)?.bytes
            assertTrue(pngBytes != null && pngBytes.isNotEmpty(), "Rendered frame must encode non-empty PNG bytes")
        } finally {
            scene.close()
            driver.close()
        }
    }

    @Test
    fun testCoreScreensAndModalsRenderAndroidViewport() {
        val density = 2.625f
        val w = (412 * density).roundToInt()
        val h = (915 * density).roundToInt()

        renderInMemory(w, h, density, PointerType.Touch) { controller, dbService, pump, clickPx ->
            controller.navigateToHome()
            pump(4)
            controller.navigateToTools()
            pump(4)
            controller.navigateToCalendar()
            pump(4)
            controller.navigateToTimer()
            pump(4)
            controller.onToggleTimerMode()
            pump(4)
            controller.navigateToStopwatch()
            pump(4)
            controller.navigateToHabits()
            pump(4)

            controller.openSettings()
            pump(6)
            assertTrue(controller.isModalActive, "Settings modal must be active on Android viewport")
            controller.dismissActiveModal()
            pump(6)

            controller.openQuickAdd()
            pump(6)
            assertTrue(controller.isModalActive, "QuickAdd modal must be active on Android viewport")
            controller.dismissActiveModal()
            pump(6)

            dbService.createTask(title = "Smoke Android Task", quadrant = Quadrant.Q1)
            controller.navigateToHome()
            pump(6)
            clickPx(110f * density, 155f * density)
            pump(8)
            assertTrue(controller.isModalActive, "TaskDetails modal must open on Android viewport")
        }
    }

    @Test
    fun testCoreScreensAndModalsRenderDesktopViewport() {
        renderInMemory(1100, 780, 1f, PointerType.Mouse) { controller, dbService, pump, clickPx ->
            controller.navigateToHome()
            pump(4)
            controller.navigateToTools()
            pump(4)
            controller.navigateToCalendar()
            pump(4)
            controller.navigateToTimer()
            pump(4)
            controller.onToggleTimerMode()
            pump(4)
            controller.navigateToStopwatch()
            pump(4)
            controller.navigateToHabits()
            pump(4)

            controller.openQuickAdd()
            pump(6)
            assertTrue(controller.isModalActive, "QuickAdd modal must be active on Desktop viewport")
            controller.dismissActiveModal()
            pump(6)

            controller.openSettings()
            pump(6)
            assertTrue(controller.isModalActive, "Settings modal must be active on Desktop viewport")
            controller.dismissActiveModal()
            pump(6)

            dbService.createTask(title = "Smoke Desktop Task", quadrant = Quadrant.Q1)
            controller.navigateToHome()
            pump(6)
            clickPx(140f, 165f)
            pump(8)
            assertTrue(controller.isModalActive, "TaskDetails modal must open on Desktop viewport")
        }
    }
}
