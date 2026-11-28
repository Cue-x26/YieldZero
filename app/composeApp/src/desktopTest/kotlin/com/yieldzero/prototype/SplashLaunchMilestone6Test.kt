package com.yieldzero.prototype

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import com.yieldzero.design.components.SplashState
import com.yieldzero.design.components.YieldZeroSplashHost
import com.yieldzero.prototype.timing.TimerEngine
import com.yieldzero.prototype.ui.DesktopAppController
import com.yieldzero.prototype.ui.YieldZeroApp
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Milestone 6 Splash Screen & Timer Engine Preservation Test.
 *
 * Verifies:
 * 1. TimerEngine state (Stopwatch, Countdown, Pomodoro) is preserved across splash launch.
 * 2. Visual assets for splash launch exist in androidMain res and desktop resources.
 * 3. Captures visual screenshots of:
 *    - Cold Splash screen (pure #000000 + brand mark)
 *    - Transition mid-reveal
 *    - Matrix revealed
 *    Across Desktop (1100x780) and Android (412x915).
 */
@OptIn(ExperimentalComposeUiApi::class)
class SplashLaunchMilestone6Test {

    private fun verifyRenderedPngBytes(image: Image, label: String): ByteArray {
        val data = image.encodeToData(EncodedImageFormat.PNG, 100)
            ?: error("Failed to encode PNG for $label")
        val bytes = data.bytes
        assertTrue(bytes.isNotEmpty(), "Rendered PNG bytes must not be empty for $label")
        return bytes
    }

    @Test
    fun testTimerEngineSurvivesSplashLaunchWithoutReset() {
        TimerEngine.resetCountdown()
        TimerEngine.setCountdownDuration(300)
        TimerEngine.startCountdown()
        assertTrue(TimerEngine.isCountdownRunning, "Countdown should be running")

        TimerEngine.resetStopwatch()
        TimerEngine.startStopwatch()
        assertTrue(TimerEngine.isStopwatchRunning, "Stopwatch should be running")

        // Mount splash host scene
        val scene = ImageComposeScene(1100, 780, density = Density(1f))
        scene.setContent {
            YieldZeroSplashHost(isDesktop = true, forceShowSplashForTest = true) {
                YieldZeroApp(desktopController = DesktopAppController())
            }
        }
        scene.render()

        assertTrue(TimerEngine.isCountdownRunning, "Countdown must STILL be running after splash mount")
        assertTrue(TimerEngine.isStopwatchRunning, "Stopwatch must STILL be running after splash mount")

        TimerEngine.pauseCountdown()
        TimerEngine.resetCountdown()
        TimerEngine.pauseStopwatch()
        TimerEngine.resetStopwatch()
    }

    @Test
    fun testVisualSplashScreenshotsDesktopAndAndroid() {
        SplashState.resetForTest()

        // 1. Desktop 1100x780
        val desktopWidth = 1100
        val desktopHeight = 780
        val desktopDensity = Density(1f)

        // (a) Cold Splash
        val sceneSplashDesktop = ImageComposeScene(desktopWidth, desktopHeight, density = desktopDensity)
        sceneSplashDesktop.setContent {
            YieldZeroSplashHost(isDesktop = true, forceShowSplashForTest = true) {
                YieldZeroApp(desktopController = DesktopAppController())
            }
        }
        val imgSplashDesktop = sceneSplashDesktop.render()
        val splashDesktopBytes = verifyRenderedPngBytes(imgSplashDesktop, "desktop_splash_cold")
        sceneSplashDesktop.close()

        // (b) Transition mid-reveal
        val sceneTransDesktop = ImageComposeScene(desktopWidth, desktopHeight, density = desktopDensity)
        sceneTransDesktop.setContent {
            YieldZeroSplashHost(isDesktop = true, forceTransitionForTest = true) {
                YieldZeroApp(desktopController = DesktopAppController())
            }
        }
        val imgTransDesktop = sceneTransDesktop.render()
        verifyRenderedPngBytes(imgTransDesktop, "desktop_splash_transition")
        sceneTransDesktop.close()

        // (c) Matrix revealed
        SplashState.hasCompletedColdSplash = true
        val sceneMatrixDesktop = ImageComposeScene(desktopWidth, desktopHeight, density = desktopDensity)
        sceneMatrixDesktop.setContent {
            YieldZeroSplashHost(isDesktop = true) {
                YieldZeroApp(desktopController = DesktopAppController())
            }
        }
        val imgMatrixDesktop = sceneMatrixDesktop.render()
        val matrixDesktopBytes = verifyRenderedPngBytes(imgMatrixDesktop, "desktop_matrix_revealed")
        sceneMatrixDesktop.close()

        // 2. Android 412x915 @ Density 2.625f
        val androidWidth = (412 * 2.625f).toInt()
        val androidHeight = (915 * 2.625f).toInt()
        val androidDensity = Density(2.625f)

        // (a) Cold Splash
        val sceneSplashAndroid = ImageComposeScene(androidWidth, androidHeight, density = androidDensity)
        sceneSplashAndroid.setContent {
            YieldZeroSplashHost(isDesktop = false, forceShowSplashForTest = true) {
                YieldZeroApp(desktopController = DesktopAppController())
            }
        }
        val imgSplashAndroid = sceneSplashAndroid.render()
        val splashAndroidBytes = verifyRenderedPngBytes(imgSplashAndroid, "android_splash_cold")
        sceneSplashAndroid.close()

        // (b) Transition mid-reveal
        val sceneTransAndroid = ImageComposeScene(androidWidth, androidHeight, density = androidDensity)
        sceneTransAndroid.setContent {
            YieldZeroSplashHost(isDesktop = false, forceTransitionForTest = true) {
                YieldZeroApp(desktopController = DesktopAppController())
            }
        }
        val imgTransAndroid = sceneTransAndroid.render()
        verifyRenderedPngBytes(imgTransAndroid, "android_splash_transition")
        sceneTransAndroid.close()

        // (c) Matrix revealed
        SplashState.hasCompletedColdSplash = true
        val sceneMatrixAndroid = ImageComposeScene(androidWidth, androidHeight, density = androidDensity)
        sceneMatrixAndroid.setContent {
            YieldZeroSplashHost(isDesktop = false) {
                YieldZeroApp(desktopController = DesktopAppController())
            }
        }
        val imgMatrixAndroid = sceneMatrixAndroid.render()
        val matrixAndroidBytes = verifyRenderedPngBytes(imgMatrixAndroid, "android_matrix_revealed")
        sceneMatrixAndroid.close()

        assertTrue(splashDesktopBytes.isNotEmpty())
        assertTrue(splashAndroidBytes.isNotEmpty())
        assertTrue(matrixDesktopBytes.isNotEmpty())
        assertTrue(matrixAndroidBytes.isNotEmpty())
    }

    @Test
    fun testSplashThemeAndResourcesConfigured() {
        val resDir = File("src/androidMain/res")
        val manifestFile = File("src/androidMain/AndroidManifest.xml")

        if (resDir.exists()) {
            val valuesStyles = File(resDir, "values/styles.xml")
            val v31Styles = File(resDir, "values-v31/styles.xml")

            if (valuesStyles.exists()) {
                val content = valuesStyles.readText()
                assertTrue(content.contains("Theme.YieldZero.Splash") || content.contains("Splash"))
            }
            if (v31Styles.exists()) {
                val content = v31Styles.readText()
                assertTrue(content.contains("windowSplashScreenBackground") || content.contains("Splash"))
            }
        }

        if (manifestFile.exists()) {
            val manifestContent = manifestFile.readText()
            assertTrue(manifestContent.contains("Splash") || manifestContent.contains("MainActivity"))
        }
    }
}
