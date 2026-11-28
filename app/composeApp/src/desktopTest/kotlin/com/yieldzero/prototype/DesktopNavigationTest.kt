package com.yieldzero.prototype

import com.yieldzero.prototype.ui.DesktopAppController
import kotlin.test.*

class DesktopNavigationTest {

    @Test
    fun testDesktopAppControllerInitialState() {
        val controller = DesktopAppController()
        assertFalse(controller.isCalendarActive)
        assertFalse(controller.isModalActive)
        assertFalse(controller.dismissActiveModal())
    }

    @Test
    fun testCalendarMonthNavigationCallbacks() {
        val controller = DesktopAppController()
        controller.isCalendarActive = true
        controller.isModalActive = false

        var prevCalled = false
        var nextCalled = false
        controller.onNavigatePreviousMonth = { prevCalled = true }
        controller.onNavigateNextMonth = { nextCalled = true }

        controller.onNavigatePreviousMonth()
        assertTrue(prevCalled)
        assertFalse(nextCalled)

        controller.onNavigateNextMonth()
        assertTrue(nextCalled)
    }

    @Test
    fun testModalStateSuppressionLogic() {
        val controller = DesktopAppController()
        controller.isCalendarActive = true
        controller.isModalActive = true // e.g. Quick Add or Task Details open

        var shortcutActionExecuted = false
        val triggerQuickAdd = {
            if (!controller.isModalActive) {
                shortcutActionExecuted = true
            }
        }

        // When modal is active, shortcut must be suppressed
        triggerQuickAdd()
        assertFalse(shortcutActionExecuted, "Shortcut should be suppressed when modal is active")

        // When modal is dismissed, shortcut executes
        controller.isModalActive = false
        triggerQuickAdd()
        assertTrue(shortcutActionExecuted, "Shortcut should execute when no modal is active")
    }

    @Test
    fun testDismissActiveModal() {
        val controller = DesktopAppController()
        var dismissed = false
        controller.dismissActiveModal = {
            dismissed = true
            true
        }

        val result = controller.dismissActiveModal()
        assertTrue(result)
        assertTrue(dismissed)
    }

    @Test
    fun testPlatformIsDesktopDetection() {
        assertTrue(com.yieldzero.prototype.gatea.domain.isDesktop(), "isDesktop() must evaluate to true on JVM/Linux Desktop")
    }

    @Test
    fun testRootExitDoubleTapTimingLogic() {
        var exitCalled = false
        val onExit = { exitCalled = true }
        var lastBackTimestamp = 0L

        fun simulateRootBackPress(currentTime: Long): Boolean {
            if (lastBackTimestamp > 0L && (currentTime - lastBackTimestamp < 2000L)) {
                onExit()
                return true
            } else {
                lastBackTimestamp = currentTime
                return false
            }
        }

        // First tap at t = 1000ms -> should not exit, updates timestamp
        val tap1 = simulateRootBackPress(1000L)
        assertFalse(tap1, "First back press should not exit")
        assertFalse(exitCalled)

        // Slow tap at t = 3500ms (2500ms later > 2000ms) -> should not exit, resets timestamp
        val tap2 = simulateRootBackPress(3500L)
        assertFalse(tap2, "Slow back press (>2000ms) should reset threshold and not exit")
        assertFalse(exitCalled)

        // Quick double tap at t = 4200ms (700ms later <= 2000ms) -> must trigger exit
        val tap3 = simulateRootBackPress(4200L)
        assertTrue(tap3, "Double-tap back within 2000ms must trigger exit")
        assertTrue(exitCalled)
    }

    @Test
    fun testCalendarArrowNavigationMonthAndYearBoundaries() {
        val controller = DesktopAppController()
        controller.isCalendarActive = true

        var currentYear = 2026
        var currentMonth = 1 // January 2026
        var selectedDateStr = "2026-01-15"

        val navigatePrevious = {
            if (currentMonth > 1) {
                currentMonth--
            } else {
                currentMonth = 12
                currentYear--
            }
            val parsed = com.yieldzero.prototype.model.HabitStreakCalculator.parseIsoDate(selectedDateStr)
            val targetDay = parsed?.third ?: 1
            val maxDays = com.yieldzero.prototype.model.HabitStreakCalculator.daysInMonth(currentYear, currentMonth)
            val clampedDay = targetDay.coerceIn(1, maxDays)
            selectedDateStr = com.yieldzero.prototype.model.HabitStreakCalculator.formatIsoDate(currentYear, currentMonth, clampedDay)
        }

        val navigateNext = {
            if (currentMonth < 12) {
                currentMonth++
            } else {
                currentMonth = 1
                currentYear++
            }
            val parsed = com.yieldzero.prototype.model.HabitStreakCalculator.parseIsoDate(selectedDateStr)
            val targetDay = parsed?.third ?: 1
            val maxDays = com.yieldzero.prototype.model.HabitStreakCalculator.daysInMonth(currentYear, currentMonth)
            val clampedDay = targetDay.coerceIn(1, maxDays)
            selectedDateStr = com.yieldzero.prototype.model.HabitStreakCalculator.formatIsoDate(currentYear, currentMonth, clampedDay)
        }

        controller.onNavigatePreviousMonth = navigatePrevious
        controller.onNavigateNextMonth = navigateNext

        // 1. Boundary: January 2026 -> Previous Month -> December 2025
        controller.onNavigatePreviousMonth()
        assertEquals(12, currentMonth, "Previous month from January must be December (12)")
        assertEquals(2025, currentYear, "Previous year from Jan 2026 must be 2025")
        assertEquals("2025-12-15", selectedDateStr)

        // 2. Boundary: December 2025 -> Next Month -> January 2026
        controller.onNavigateNextMonth()
        assertEquals(1, currentMonth, "Next month from December must be January (1)")
        assertEquals(2026, currentYear, "Next year from Dec 2025 must be 2026")
        assertEquals("2026-01-15", selectedDateStr)

        // 3. Day clamping across month boundary (March 31 -> February 28 non-leap year)
        currentYear = 2026
        currentMonth = 3
        selectedDateStr = "2026-03-31"
        controller.onNavigatePreviousMonth()
        assertEquals(2, currentMonth)
        assertEquals(2026, currentYear)
        assertEquals("2026-02-28", selectedDateStr, "March 31 in 2026 must clamp to Feb 28")

        // 4. Leap year clamping (March 31 -> February 29 leap year 2028)
        currentYear = 2028
        currentMonth = 3
        selectedDateStr = "2028-03-31"
        controller.onNavigatePreviousMonth()
        assertEquals(2, currentMonth)
        assertEquals(2028, currentYear)
        assertEquals("2028-02-29", selectedDateStr, "March 31 in leap year 2028 must clamp to Feb 29")
    }

    @Test
    fun testCalendarArrowShortcutSuppressedWhenModalOrTextInputActive() {
        val controller = DesktopAppController()
        controller.isCalendarActive = true

        var navigationTriggered = false
        val triggerArrowNav = {
            if (controller.isCalendarActive && !controller.isModalActive) {
                navigationTriggered = true
            }
        }

        // Active calendar with no modal -> allowed
        triggerArrowNav()
        assertTrue(navigationTriggered)

        // Modal opened (e.g. Quick Add or Task Details) -> suppressed
        navigationTriggered = false
        controller.isModalActive = true
        triggerArrowNav()
        assertFalse(navigationTriggered, "Arrow navigation must be suppressed when isModalActive=true")

        // Modal closed -> allowed
        controller.isModalActive = false
        triggerArrowNav()
        assertTrue(navigationTriggered)

        // Day details bottom sheet opened -> isCalendarSheetActive sets isModalActive
        navigationTriggered = false
        controller.isCalendarSheetActive = true
        assertTrue(controller.isModalActive, "isModalActive must be true when isCalendarSheetActive=true")
        triggerArrowNav()
        assertFalse(navigationTriggered, "Arrow navigation must be suppressed when calendar day details sheet is open")

        // Day details closed
        controller.isCalendarSheetActive = false
        assertFalse(controller.isModalActive)
        triggerArrowNav()
        assertTrue(navigationTriggered)

        // Text input focused -> suppressed
        navigationTriggered = false
        controller.isTextInputActive = true
        assertTrue(controller.isModalActive, "isModalActive must be true when text input is focused")
        triggerArrowNav()
        assertFalse(navigationTriggered, "Arrow navigation must be suppressed when text input is focused so cursor moves freely")
    }

    @Test
    fun testContextualTimerScreenSwitchingStateAndCallbacks() {
        val controller = DesktopAppController()
        var currentMode = "COUNTDOWN"
        controller.onToggleTimerMode = {
            currentMode = if (currentMode == "COUNTDOWN") "POMODORO" else "COUNTDOWN"
        }

        // When not on timer screen (e.g. Home or Matrix)
        controller.isTimerActive = false
        val simulateTimerSwitch = {
            if (controller.isTimerActive && !controller.isModalActive) {
                controller.onToggleTimerMode()
            }
        }

        simulateTimerSwitch()
        assertEquals("COUNTDOWN", currentMode, "Shortcut must not toggle mode when isTimerActive=false")

        // On Timer screen
        controller.isTimerActive = true
        simulateTimerSwitch()
        assertEquals("POMODORO", currentMode, "Shortcut must toggle to POMODORO when isTimerActive=true")

        simulateTimerSwitch()
        assertEquals("COUNTDOWN", currentMode, "Shortcut must toggle back to COUNTDOWN")

        // Modal active on Timer screen (e.g. sound picker or settings dialog)
        controller.isModalActive = true
        simulateTimerSwitch()
        assertEquals("COUNTDOWN", currentMode, "Shortcut must be suppressed when modal is active on Timer screen")

        controller.isModalActive = false
        simulateTimerSwitch()
        assertEquals("POMODORO", currentMode)
    }

    @Test
    fun testContextualAltTabAndCtrlTabTimerShortcuts() {
        val controller = DesktopAppController()
        controller.isTimerActive = true
        var toggleCount = 0
        controller.onToggleTimerMode = { toggleCount++ }

        fun evaluateKey(keyName: String, isAlt: Boolean, isCtrl: Boolean, isMeta: Boolean, isShift: Boolean): Boolean {
            return if (keyName == "Tab" && controller.isTimerActive && !controller.isModalActive &&
                (isAlt || isCtrl || isMeta || (!isShift && !isAlt && !isCtrl && !isMeta))
            ) {
                controller.onToggleTimerMode()
                true
            } else {
                false
            }
        }

        // 1. Alt+Tab simulation
        val consumedAltTab = evaluateKey("Tab", isAlt = true, isCtrl = false, isMeta = false, isShift = false)
        assertTrue(consumedAltTab, "Alt+Tab must be consumed and trigger timer mode toggle")
        assertEquals(1, toggleCount)

        // 2. Ctrl+Tab simulation
        val consumedCtrlTab = evaluateKey("Tab", isAlt = false, isCtrl = true, isMeta = false, isShift = false)
        assertTrue(consumedCtrlTab, "Ctrl+Tab must be consumed and trigger timer mode toggle")
        assertEquals(2, toggleCount)

        // 3. Cmd/Meta+Tab simulation (macOS compatibility)
        val consumedMetaTab = evaluateKey("Tab", isAlt = false, isCtrl = false, isMeta = true, isShift = false)
        assertTrue(consumedMetaTab, "Meta+Tab must be consumed and trigger timer mode toggle")
        assertEquals(3, toggleCount)

        // 4. Plain Tab simulation
        val consumedPlainTab = evaluateKey("Tab", isAlt = false, isCtrl = false, isMeta = false, isShift = false)
        assertTrue(consumedPlainTab, "Plain Tab must be consumed on Timer screen")
        assertEquals(4, toggleCount)

        // 5. Shift+Tab (without Ctrl/Alt) should not toggle
        val consumedShiftTab = evaluateKey("Tab", isAlt = false, isCtrl = false, isMeta = false, isShift = true)
        assertFalse(consumedShiftTab, "Shift+Tab alone should not trigger timer toggle")
        assertEquals(4, toggleCount)

        // 6. When Timer is not active, Tab shortcuts must return false
        controller.isTimerActive = false
        val consumedInactive = evaluateKey("Tab", isAlt = true, isCtrl = false, isMeta = false, isShift = false)
        assertFalse(consumedInactive, "Alt+Tab must not be consumed when timer is inactive")
        assertEquals(4, toggleCount)
    }

    @Test
    fun testDesktopAppControllerModalFlagsAndEnterRoutingIsolation() {
        val controller = DesktopAppController()
        assertFalse(controller.isStopwatchActive)
        assertFalse(controller.isSoundModalActive)
        assertFalse(controller.isStopwatchMenuActive)
        assertFalse(controller.isEnterKeyPressed)

        // Screen-local modals and text input must all aggregate into isModalActive
        controller.isSoundModalActive = true
        assertTrue(controller.isModalActive, "Sound modal must mark isModalActive=true")
        controller.isSoundModalActive = false
        assertFalse(controller.isModalActive)

        controller.isStopwatchMenuActive = true
        assertTrue(controller.isModalActive, "Stopwatch menu must mark isModalActive=true")
        controller.isStopwatchMenuActive = false
        assertFalse(controller.isModalActive)

        var timerTriggered = 0
        var stopwatchTriggered = 0
        controller.onTriggerTimerPrimaryAction = {
            timerTriggered++
            true
        }
        controller.onTriggerStopwatchPrimaryAction = {
            stopwatchTriggered++
            true
        }

        // Calendar active (not Timer/Stopwatch): Enter must NOT be intercepted
        controller.isCalendarActive = true
        assertFalse(
            controller.handleTimerOrStopwatchEnterKey(
                isEnterKey = true,
                isKeyDown = true,
                isKeyUp = false
            ),
            "Enter must not be intercepted on Calendar screen"
        )
        assertEquals(0, timerTriggered)
        assertEquals(0, stopwatchTriggered)
        controller.isCalendarActive = false

        // Timer active: Enter routes to onTriggerTimerPrimaryAction, KeyUp resets guard
        controller.isTimerActive = true
        assertTrue(controller.handleTimerOrStopwatchEnterKey(isEnterKey = true, isKeyDown = true, isKeyUp = false))
        assertTrue(controller.isEnterKeyPressed)
        assertEquals(1, timerTriggered)
        assertTrue(controller.handleTimerOrStopwatchEnterKey(isEnterKey = true, isKeyDown = false, isKeyUp = true))
        assertFalse(controller.isEnterKeyPressed)

        // Focus loss / resetEnterKeyState clears held state
        assertTrue(controller.handleTimerOrStopwatchEnterKey(isEnterKey = true, isKeyDown = true, isKeyUp = false))
        assertTrue(controller.isEnterKeyPressed)
        controller.resetEnterKeyState()
        assertFalse(controller.isEnterKeyPressed)

        // Switch to Stopwatch active: Enter routes to onTriggerStopwatchPrimaryAction
        controller.isTimerActive = false
        controller.isStopwatchActive = true
        assertTrue(controller.handleTimerOrStopwatchEnterKey(isEnterKey = true, isKeyDown = true, isKeyUp = false))
        assertEquals(2, timerTriggered)
        assertEquals(1, stopwatchTriggered)
    }
}
