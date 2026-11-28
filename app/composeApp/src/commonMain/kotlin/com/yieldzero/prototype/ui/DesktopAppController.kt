package com.yieldzero.prototype.ui

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import com.yieldzero.prototype.timing.EnterKeyPressGuard

/**
 * Desktop App Controller for global keyboard navigation, external event injection,
 * and contextual desktop shortcut dispatch.
 *
 * Manages:
 * 1. Global navigation (Ctrl+1 through Ctrl+6, Ctrl+N, Ctrl+,).
 * 2. Escape hierarchy and active modal dismissal.
 * 3. Calendar month navigation (Left/Right arrow keys with month/year boundary handling).
 * 4. Contextual timer screen switching (Alt+Tab / Ctrl+Tab / Tab between Countdown & Pomodoro).
 * 5. Authoritative Enter primary-action routing for Timer (Countdown/Pomodoro) & Stopwatch
 *    with KeyDown/KeyUp hold-repeat protection.
 * 6. Modal and text-input suppression logic.
 */
class DesktopAppController {
    var openQuickAdd: () -> Unit = {}
    var dismissActiveModal: () -> Boolean = { false }
    var navigateToHome: () -> Unit = {}
    var navigateToTools: () -> Unit = {}
    var navigateToCalendar: () -> Unit = {}
    var navigateToTimer: () -> Unit = {}
    var navigateToStopwatch: () -> Unit = {}
    var navigateToHabits: () -> Unit = {}
    var openSettings: () -> Unit = {}

    // Calendar & Modal Context for keyboard navigation
    var isCalendarActive: Boolean = false
    var isCalendarSheetActive: Boolean = false
    var isSoundModalActive: Boolean = false
    var isStopwatchMenuActive: Boolean = false
    var isTextInputActive: Boolean = false
    private var _isModalActive: Boolean = false

    var isModalActive: Boolean
        get() = _isModalActive || isCalendarSheetActive || isSoundModalActive || isStopwatchMenuActive || isTextInputActive
        set(value) {
            _isModalActive = value
        }

    var onNavigatePreviousMonth: () -> Unit = {}
    var onNavigateNextMonth: () -> Unit = {}

    // Contextual Timer screen switching (Countdown <-> Pomodoro)
    var isTimerActive: Boolean = false
    var isStopwatchActive: Boolean = false
    var onToggleTimerMode: () -> Unit = {}

    // Authoritative primary action callbacks for active Timer / Stopwatch screens
    var onTriggerTimerPrimaryAction: () -> Boolean = { false }
    var onTriggerStopwatchPrimaryAction: () -> Boolean = { false }

    // Hold-repeat protection: true between initial KeyDown and KeyUp for Enter/NumPadEnter
    private val enterKeyGuard = EnterKeyPressGuard()
    val isEnterKeyPressed: Boolean
        get() = enterKeyGuard.isPressed

    fun resetEnterKeyState() {
        enterKeyGuard.reset()
    }

    /**
     * Single authoritative handler for Enter / NumPadEnter on active Timer (Countdown / Pomodoro)
     * and Stopwatch screens across Desktop Window, Android Activity, and Compose root.
     *
     * Guarantees:
     * - Fires ONCE per physical key press (blocks OS auto-repeat while held).
     * - Consumes both KeyDown and KeyUp so child clickable nodes cannot double-fire.
     * - Never intercepts when any modal/dialog/sheet/menu or text input is active.
     */
    fun handleTimerOrStopwatchEnterKey(
        isEnterKey: Boolean,
        isKeyDown: Boolean,
        isKeyUp: Boolean,
        hasDisallowedModifier: Boolean = false,
        isRepeat: Boolean = false
    ): Boolean {
        if (!isEnterKey) return false
        val isTargetScreenActive = isTimerActive || isStopwatchActive
        if (!isTargetScreenActive || isModalActive) {
            if (isKeyUp) {
                enterKeyGuard.onKeyUp()
            }
            return false
        }
        if (hasDisallowedModifier) {
            return false
        }
        if (isKeyUp) {
            enterKeyGuard.onKeyUp()
            return true
        }
        if (isKeyDown) {
            if (isRepeat || !enterKeyGuard.onKeyDown()) {
                return true
            }
            if (isTimerActive) {
                onTriggerTimerPrimaryAction()
            } else if (isStopwatchActive) {
                onTriggerStopwatchPrimaryAction()
            }
            return true
        }
        return false
    }

    fun handleComposeKeyEventForPrimaryAction(keyEvent: KeyEvent): Boolean {
        val isEnter = keyEvent.key == Key.Enter || keyEvent.key == Key.NumPadEnter
        if (!isEnter) return false
        return handleTimerOrStopwatchEnterKey(
            isEnterKey = true,
            isKeyDown = keyEvent.type == KeyEventType.KeyDown,
            isKeyUp = keyEvent.type == KeyEventType.KeyUp,
            hasDisallowedModifier = keyEvent.isCtrlPressed || keyEvent.isAltPressed || keyEvent.isMetaPressed,
            isRepeat = false
        )
    }
}
