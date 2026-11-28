package com.yieldzero.design.preview

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.Log
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import com.yieldzero.design.components.SplashState
import com.yieldzero.design.components.YieldZeroSplashHost
import com.yieldzero.prototype.data.DatabaseService
import com.yieldzero.prototype.data.SampleData
import com.yieldzero.prototype.gatea.db.DriverFactory
import com.yieldzero.prototype.notification.NotificationContextHolder
import com.yieldzero.prototype.notification.PlatformNotificationService
import com.yieldzero.prototype.notification.TimerStateSnapshotStore
import com.yieldzero.prototype.timing.TimerEngine
import com.yieldzero.prototype.ui.DesktopAppController
import com.yieldzero.prototype.ui.YieldZeroApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.File

class MainActivity : ComponentActivity() {
    companion object {
        @Volatile
        var appContext: Context? = null
    }

    private val appController = DesktopAppController()

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        Log.i("YieldZero", "POST_NOTIFICATIONS permission result: $isGranted")
    }

    @Volatile
    private var multicastLock: android.net.wifi.WifiManager.MulticastLock? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        appContext = applicationContext
        NotificationContextHolder.init(applicationContext)

        // Pre-warm DB/NotificationChannels/TimerSnapshot/MulticastLock on Dispatchers.IO so Frame 0 UI stays unblocked
        val prebuiltDriverFactory = DriverFactory(applicationContext)
        CoroutineScope(Dispatchers.IO).launch {
            try {
                PlatformNotificationService.initNotificationChannels(applicationContext)
                if (TimerStateSnapshotStore.restoreIfNeeded(applicationContext)) {
                    TimerEngine.notificationService.syncNotificationsFromEngine(applicationContext)
                }
            } catch (_: Exception) {}
            try {
                val svc = DatabaseService.initialize(prebuiltDriverFactory)
                svc.seedSampleDataIfEmpty(SampleData.initialTasks, SampleData.initialHabits)
            } catch (_: Exception) {}
            try {
                val wifi = applicationContext.getSystemService(Context.WIFI_SERVICE) as? android.net.wifi.WifiManager
                multicastLock = wifi?.createMulticastLock("yieldzero_sync")?.apply {
                    setReferenceCounted(true)
                    acquire()
                }
            } catch (_: Exception) {}
        }

        // Ensure window background is pure AMOLED black immediately
        window.setBackgroundDrawableResource(android.R.color.black)
        window.decorView.setBackgroundColor(android.graphics.Color.BLACK)

        // Lock Android application strictly to portrait orientation programmatically
        requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT

        // Proper Android window-insets architecture: enable edge-to-edge transparent system bars
        enableEdgeToEdge()

        // Handle API 31+ native splash screen exit animation cleanly (smooth instant fade without delay)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            splashScreen.setOnExitAnimationListener { splashScreenView ->
                val fadeOut = android.animation.ObjectAnimator.ofFloat(
                    splashScreenView,
                    android.view.View.ALPHA,
                    1f,
                    0f
                )
                fadeOut.duration = 150L
                fadeOut.interpolator = android.view.animation.AccelerateInterpolator()
                fadeOut.addListener(object : android.animation.AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: android.animation.Animator) {
                        splashScreenView.remove()
                    }
                })
                fadeOut.start()
            }
        }

        // On warm start / Activity recreation, mark cold splash complete to avoid redundant splash
        if (savedInstanceState != null) {
            SplashState.hasCompletedColdSplash = true
        }

        // Request POST_NOTIFICATIONS runtime permission on Android 13+ (API 33+)
        requestNotificationPermissionIfNeeded()

        // Safety crash logger to capture any uncaught exception on physical devices
        val defaultHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            try {
                val crashFile = File(filesDir, "last_crash.txt")
                crashFile.writeText("CRASH on Thread [${thread.name}]:\n" + Log.getStackTraceString(throwable))
            } catch (_: Exception) {}
            defaultHandler?.uncaughtException(thread, throwable)
        }

        setContent {
            val driverFactory = remember { prebuiltDriverFactory }
            var isAppContentReady by remember { mutableStateOf(DatabaseService.getInstance() != null) }
            YieldZeroSplashHost(
                isDesktop = false,
                isContentReady = isAppContentReady
            ) {
                YieldZeroApp(
                    driverFactory = driverFactory,
                    desktopController = appController,
                    onContentReady = { isAppContentReady = true },
                    onExit = { finish() }
                )
            }
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val isEnter = event.keyCode == KeyEvent.KEYCODE_ENTER || event.keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER
        if (isEnter) {
            val hasDisallowedModifier = event.isCtrlPressed || event.isAltPressed || event.isMetaPressed
            val handled = appController.handleTimerOrStopwatchEnterKey(
                isEnterKey = true,
                isKeyDown = event.action == KeyEvent.ACTION_DOWN,
                isKeyUp = event.action == KeyEvent.ACTION_UP,
                hasDisallowedModifier = hasDisallowedModifier,
                isRepeat = event.repeatCount > 0
            )
            if (handled) return true
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!hasFocus) {
            appController.resetEnterKeyState()
        }
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    fun openNotificationSettings() {
        try {
            val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
            }
            startActivity(intent)
        } catch (_: Exception) {
            val fallback = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", packageName, null)
            }
            startActivity(fallback)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        try {
            if (multicastLock?.isHeld == true) {
                multicastLock?.release()
            }
        } catch (_: Exception) {}
        if (appContext == applicationContext) {
            appContext = null
        }
        // Keep NotificationContextHolder populated for background timer service & receivers
    }
}
