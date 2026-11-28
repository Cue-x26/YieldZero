package com.yieldzero.design.tokens


import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * YieldZero Iconography Standards & Design Guidelines.
 *
 * Rules:
 * 1. Single Outline Family: Material Symbols (Outlined) or Lucide Icons.
 * 2. Uniform Stroke Weight: 1.75dp to 2.0dp.
 * 3. ZERO Decorative Emojis: Strictly forbidden in tabs, headers, buttons, labels,
 *    and empty states. The user's calendar mood emoji is the ONLY authorized exception.
 * 4. Strict Accessibility: Every icon-only element MUST specify a non-empty
 *    contentDescription string for accessibility and screen-readers.
 */
@Immutable
data class YieldZeroIconSizes(
    val micro: Dp = 14.dp,     // Task inline indicators (checklist icon, attachment clip)
    val small: Dp = 18.dp,     // Secondary actions, dropdown chevrons
    val standard: Dp = 24.dp,  // Navigation bar icons, toolbar actions, tool tiles
    val large: Dp = 32.dp,     // Empty state focal icons (rare, functional only)
    val strokeWidth: Dp = 2.dp // Standard outline stroke
)

/**
 * Semantic Icon Key Mapping for YieldZero.
 *
 * Maps abstract application concepts to unambiguous outline icon representations.
 */
object YieldZeroIcons {
    // Primary Destinations
    const val NavHomeMatrix = "grid_view"           // 2x2 grid representing Eisenhower Matrix
    const val NavTools = "apps"                     // 4-dot/apps icon representing Tools hub

    // Tools Hub Destinations
    const val ToolCalendar = "calendar_today"       // Monthly calendar
    const val ToolTimer = "timer"                   // Countdown & Pomodoro
    const val ToolStopwatch = "schedule"            // Stopwatch
    const val ToolHabits = "check_circle_outline"   // Habits checklist & streaks

    // Matrix & Task Actions
    const val TaskAdd = "add"                       // Quick-add task (+)
    const val TaskChecklist = "checklist"           // Subtasks / checklist
    const val TaskAttachment = "attach_file"        // Image attachment
    const val TaskCamera = "photo_camera"           // Camera capture
    const val TaskGallery = "image"                 // Gallery image picker
    const val TaskDelete = "delete_outline"         // Immediate delete
    const val TaskDragHandle = "drag_indicator"     // Drag & drop between quadrants
    const val TaskFilterCompleted = "visibility"    // Toggle hide/show completed

    // Timer & Stopwatch Actions
    const val Play = "play_arrow"                   // Start / Resume
    const val Pause = "pause"                       // Pause
    const val Stop = "stop"                         // Stop session
    const val Reset = "refresh"                     // Reset duration
    const val Lap = "flag"                          // Stopwatch lap
    const val SoundLibrary = "volume_up"            // Ambient sound selector

    // Settings & System
    const val Settings = "settings"
    const val Sync = "sync"
    const val SyncSuccess = "check"
    const val SyncFailed = "sync_problem"
    const val QrCode = "qr_code_scanner"            // Device pairing
    const val Backup = "archive"                    // ZIP backup
    const val Restore = "unarchive"                 // ZIP restore
    const val Close = "close"                       // Sheet close
    const val ChevronRight = "chevron_right"
}

/**
 * Direct ImageVector mappings for all active UI icons in YieldZero.
 * Strictly uses Outlined & AutoMirrored.Outlined variants for uniform weight and stroke.
 */
object YieldZeroIconVectors {
    // Navigation & Primary Chrome
    val NavHomeMatrix: ImageVector get() = VecNavHomeMatrix
    val NavTools: ImageVector get() = VecNavTools
    val ArrowBack: ImageVector get() = VecArrowBack
    val ChevronLeft: ImageVector get() = VecChevronLeft
    val ChevronRight: ImageVector get() = VecChevronRight
    val MoreVert: ImageVector get() = VecMoreVert
    val MoreHoriz: ImageVector get() = VecMoreHoriz
    val ArrowDropDown: ImageVector get() = VecArrowDropDown
    val ArrowUpward: ImageVector get() = VecArrowUpward
    val Close: ImageVector get() = VecClose
    val Clear: ImageVector get() = VecClear
    val Check: ImageVector get() = VecCheck

    // Tools Hub Tiles
    val ToolCalendar: ImageVector get() = VecToolCalendar
    val ToolTimer: ImageVector get() = VecToolTimer
    val ToolStopwatch: ImageVector get() = VecToolStopwatch
    val ToolHabits: ImageVector get() = VecToolHabits
    val Settings: ImageVector get() = VecSettings

    // Calendar & Tasks
    val Today: ImageVector get() = VecToday
    val DateRange: ImageVector get() = VecDateRange
    val Repeat: ImageVector get() = VecRepeat
    val Add: ImageVector get() = VecAdd
    val Remove: ImageVector get() = VecRemove
    val DeleteOutline: ImageVector get() = VecDeleteOutline
    val NotificationsActive: ImageVector get() = VecNotificationsActive
    val NotificationsNone: ImageVector get() = VecNotificationsNone
    val AddAPhoto: ImageVector get() = VecAddAPhoto
    val Image: ImageVector get() = VecImage

    // Audio & Settings
    val VolumeUp: ImageVector get() = VecVolumeUp
    val VolumeOff: ImageVector get() = VecVolumeOff
    val Keyboard: ImageVector get() = VecKeyboard
    val Sync: ImageVector get() = VecSync
    val Archive: ImageVector get() = VecArchive
    val KeyboardArrowUp: ImageVector get() = VecFilledKeyboardArrowUp
    val KeyboardArrowDown: ImageVector get() = VecFilledKeyboardArrowDown
    val FilledClose: ImageVector get() = VecFilledClose
    val Refresh: ImageVector get() = VecFilledRefresh
    val VideocamOff: ImageVector get() = VecFilledVideocamOff
}
