package com.yieldzero.design.tokens

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

private inline fun buildMaterialVector(
    name: String,
    autoMirror: Boolean = false,
    block: ImageVector.Builder.() -> Unit
): ImageVector = ImageVector.Builder(
    name = name,
    defaultWidth = 24.dp,
    defaultHeight = 24.dp,
    viewportWidth = 24f,
    viewportHeight = 24f,
    autoMirror = autoMirror
).apply(block).build()

// === NavHomeMatrix (Outlined.GridView, autoMirror=false) ===
internal val VecNavHomeMatrix: ImageVector by lazy {
    buildMaterialVector("Outlined.GridView", false) {
        path(fill = SolidColor(Color.Black), fillAlpha = 1.0f, strokeAlpha = 1.0f, pathFillType = PathFillType.NonZero) {
            moveTo(3.0f, 3.0f)
            verticalLineToRelative(8.0f)
            horizontalLineToRelative(8.0f)
            verticalLineTo(3.0f)
            horizontalLineTo(3.0f)
            close()
            moveTo(9.0f, 9.0f)
            horizontalLineTo(5.0f)
            verticalLineTo(5.0f)
            horizontalLineToRelative(4.0f)
            verticalLineTo(9.0f)
            close()
            moveTo(3.0f, 13.0f)
            verticalLineToRelative(8.0f)
            horizontalLineToRelative(8.0f)
            verticalLineToRelative(-8.0f)
            horizontalLineTo(3.0f)
            close()
            moveTo(9.0f, 19.0f)
            horizontalLineTo(5.0f)
            verticalLineToRelative(-4.0f)
            horizontalLineToRelative(4.0f)
            verticalLineTo(19.0f)
            close()
            moveTo(13.0f, 3.0f)
            verticalLineToRelative(8.0f)
            horizontalLineToRelative(8.0f)
            verticalLineTo(3.0f)
            horizontalLineTo(13.0f)
            close()
            moveTo(19.0f, 9.0f)
            horizontalLineToRelative(-4.0f)
            verticalLineTo(5.0f)
            horizontalLineToRelative(4.0f)
            verticalLineTo(9.0f)
            close()
            moveTo(13.0f, 13.0f)
            verticalLineToRelative(8.0f)
            horizontalLineToRelative(8.0f)
            verticalLineToRelative(-8.0f)
            horizontalLineTo(13.0f)
            close()
            moveTo(19.0f, 19.0f)
            horizontalLineToRelative(-4.0f)
            verticalLineToRelative(-4.0f)
            horizontalLineToRelative(4.0f)
            verticalLineTo(19.0f)
            close()
        }
    }
}
// === Close (Outlined.Close, autoMirror=false) ===
internal val VecClose: ImageVector by lazy {
    buildMaterialVector("Outlined.Close", false) {
        path(fill = SolidColor(Color.Black), fillAlpha = 1.0f, strokeAlpha = 1.0f, pathFillType = PathFillType.NonZero) {
            moveTo(19.0f, 6.41f)
            lineTo(17.59f, 5.0f)
            lineTo(12.0f, 10.59f)
            lineTo(6.41f, 5.0f)
            lineTo(5.0f, 6.41f)
            lineTo(10.59f, 12.0f)
            lineTo(5.0f, 17.59f)
            lineTo(6.41f, 19.0f)
            lineTo(12.0f, 13.41f)
            lineTo(17.59f, 19.0f)
            lineTo(19.0f, 17.59f)
            lineTo(13.41f, 12.0f)
            lineTo(19.0f, 6.41f)
            close()
        }
    }
}
// === NavTools (Outlined.Apps, autoMirror=false) ===
internal val VecNavTools: ImageVector by lazy {
    buildMaterialVector("Outlined.Apps", false) {
        path(fill = SolidColor(Color.Black), fillAlpha = 1.0f, strokeAlpha = 1.0f, pathFillType = PathFillType.NonZero) {
            moveTo(4.0f, 8.0f)
            horizontalLineToRelative(4.0f)
            lineTo(8.0f, 4.0f)
            lineTo(4.0f, 4.0f)
            verticalLineToRelative(4.0f)
            close()
            moveTo(10.0f, 20.0f)
            horizontalLineToRelative(4.0f)
            verticalLineToRelative(-4.0f)
            horizontalLineToRelative(-4.0f)
            verticalLineToRelative(4.0f)
            close()
            moveTo(4.0f, 20.0f)
            horizontalLineToRelative(4.0f)
            verticalLineToRelative(-4.0f)
            lineTo(4.0f, 16.0f)
            verticalLineToRelative(4.0f)
            close()
            moveTo(4.0f, 14.0f)
            horizontalLineToRelative(4.0f)
            verticalLineToRelative(-4.0f)
            lineTo(4.0f, 10.0f)
            verticalLineToRelative(4.0f)
            close()
            moveTo(10.0f, 14.0f)
            horizontalLineToRelative(4.0f)
            verticalLineToRelative(-4.0f)
            horizontalLineToRelative(-4.0f)
            verticalLineToRelative(4.0f)
            close()
            moveTo(16.0f, 4.0f)
            verticalLineToRelative(4.0f)
            horizontalLineToRelative(4.0f)
            lineTo(20.0f, 4.0f)
            horizontalLineToRelative(-4.0f)
            close()
            moveTo(10.0f, 8.0f)
            horizontalLineToRelative(4.0f)
            lineTo(14.0f, 4.0f)
            horizontalLineToRelative(-4.0f)
            verticalLineToRelative(4.0f)
            close()
            moveTo(16.0f, 14.0f)
            horizontalLineToRelative(4.0f)
            verticalLineToRelative(-4.0f)
            horizontalLineToRelative(-4.0f)
            verticalLineToRelative(4.0f)
            close()
            moveTo(16.0f, 20.0f)
            horizontalLineToRelative(4.0f)
            verticalLineToRelative(-4.0f)
            horizontalLineToRelative(-4.0f)
            verticalLineToRelative(4.0f)
            close()
        }
    }
}
// === ArrowBack (AutoMirrored.Outlined.ArrowBack, autoMirror=true) ===
internal val VecArrowBack: ImageVector by lazy {
    buildMaterialVector("AutoMirrored.Outlined.ArrowBack", true) {
        path(fill = SolidColor(Color.Black), fillAlpha = 1.0f, strokeAlpha = 1.0f, pathFillType = PathFillType.NonZero) {
            moveTo(20.0f, 11.0f)
            horizontalLineTo(7.83f)
            lineToRelative(5.59f, -5.59f)
            lineTo(12.0f, 4.0f)
            lineToRelative(-8.0f, 8.0f)
            lineToRelative(8.0f, 8.0f)
            lineToRelative(1.41f, -1.41f)
            lineTo(7.83f, 13.0f)
            horizontalLineTo(20.0f)
            verticalLineToRelative(-2.0f)
            close()
        }
    }
}
// === ChevronLeft (Outlined.ChevronLeft, autoMirror=false) ===
internal val VecChevronLeft: ImageVector by lazy {
    buildMaterialVector("Outlined.ChevronLeft", false) {
        path(fill = SolidColor(Color.Black), fillAlpha = 1.0f, strokeAlpha = 1.0f, pathFillType = PathFillType.NonZero) {
            moveTo(15.41f, 7.41f)
            lineTo(14.0f, 6.0f)
            lineToRelative(-6.0f, 6.0f)
            lineToRelative(6.0f, 6.0f)
            lineToRelative(1.41f, -1.41f)
            lineTo(10.83f, 12.0f)
            lineToRelative(4.58f, -4.59f)
            close()
        }
    }
}
// === ChevronRight (Outlined.ChevronRight, autoMirror=false) ===
internal val VecChevronRight: ImageVector by lazy {
    buildMaterialVector("Outlined.ChevronRight", false) {
        path(fill = SolidColor(Color.Black), fillAlpha = 1.0f, strokeAlpha = 1.0f, pathFillType = PathFillType.NonZero) {
            moveTo(10.0f, 6.0f)
            lineTo(8.59f, 7.41f)
            lineTo(13.17f, 12.0f)
            lineToRelative(-4.58f, 4.59f)
            lineTo(10.0f, 18.0f)
            lineToRelative(6.0f, -6.0f)
            lineToRelative(-6.0f, -6.0f)
            close()
        }
    }
}
// === MoreVert (Outlined.MoreVert, autoMirror=false) ===
internal val VecMoreVert: ImageVector by lazy {
    buildMaterialVector("Outlined.MoreVert", false) {
        path(fill = SolidColor(Color.Black), fillAlpha = 1.0f, strokeAlpha = 1.0f, pathFillType = PathFillType.NonZero) {
            moveTo(12.0f, 8.0f)
            curveToRelative(1.1f, 0.0f, 2.0f, -0.9f, 2.0f, -2.0f)
            reflectiveCurveToRelative(-0.9f, -2.0f, -2.0f, -2.0f)
            reflectiveCurveToRelative(-2.0f, 0.9f, -2.0f, 2.0f)
            reflectiveCurveToRelative(0.9f, 2.0f, 2.0f, 2.0f)
            close()
            moveTo(12.0f, 10.0f)
            curveToRelative(-1.1f, 0.0f, -2.0f, 0.9f, -2.0f, 2.0f)
            reflectiveCurveToRelative(0.9f, 2.0f, 2.0f, 2.0f)
            reflectiveCurveToRelative(2.0f, -0.9f, 2.0f, -2.0f)
            reflectiveCurveToRelative(-0.9f, -2.0f, -2.0f, -2.0f)
            close()
            moveTo(12.0f, 16.0f)
            curveToRelative(-1.1f, 0.0f, -2.0f, 0.9f, -2.0f, 2.0f)
            reflectiveCurveToRelative(0.9f, 2.0f, 2.0f, 2.0f)
            reflectiveCurveToRelative(2.0f, -0.9f, 2.0f, -2.0f)
            reflectiveCurveToRelative(-0.9f, -2.0f, -2.0f, -2.0f)
            close()
        }
    }
}
// === MoreHoriz (Outlined.MoreHoriz, autoMirror=false) ===
internal val VecMoreHoriz: ImageVector by lazy {
    buildMaterialVector("Outlined.MoreHoriz", false) {
        path(fill = SolidColor(Color.Black), fillAlpha = 1.0f, strokeAlpha = 1.0f, pathFillType = PathFillType.NonZero) {
            moveTo(6.0f, 10.0f)
            curveToRelative(-1.1f, 0.0f, -2.0f, 0.9f, -2.0f, 2.0f)
            reflectiveCurveToRelative(0.9f, 2.0f, 2.0f, 2.0f)
            reflectiveCurveToRelative(2.0f, -0.9f, 2.0f, -2.0f)
            reflectiveCurveToRelative(-0.9f, -2.0f, -2.0f, -2.0f)
            close()
            moveTo(18.0f, 10.0f)
            curveToRelative(-1.1f, 0.0f, -2.0f, 0.9f, -2.0f, 2.0f)
            reflectiveCurveToRelative(0.9f, 2.0f, 2.0f, 2.0f)
            reflectiveCurveToRelative(2.0f, -0.9f, 2.0f, -2.0f)
            reflectiveCurveToRelative(-0.9f, -2.0f, -2.0f, -2.0f)
            close()
            moveTo(12.0f, 10.0f)
            curveToRelative(-1.1f, 0.0f, -2.0f, 0.9f, -2.0f, 2.0f)
            reflectiveCurveToRelative(0.9f, 2.0f, 2.0f, 2.0f)
            reflectiveCurveToRelative(2.0f, -0.9f, 2.0f, -2.0f)
            reflectiveCurveToRelative(-0.9f, -2.0f, -2.0f, -2.0f)
            close()
        }
    }
}
// === ArrowDropDown (Outlined.ArrowDropDown, autoMirror=false) ===
internal val VecArrowDropDown: ImageVector by lazy {
    buildMaterialVector("Outlined.ArrowDropDown", false) {
        path(fill = SolidColor(Color.Black), fillAlpha = 1.0f, strokeAlpha = 1.0f, pathFillType = PathFillType.NonZero) {
            moveTo(7.0f, 10.0f)
            lineToRelative(5.0f, 5.0f)
            lineToRelative(5.0f, -5.0f)
            horizontalLineTo(7.0f)
            close()
        }
    }
}
// === ArrowUpward (Outlined.ArrowUpward, autoMirror=false) ===
internal val VecArrowUpward: ImageVector by lazy {
    buildMaterialVector("Outlined.ArrowUpward", false) {
        path(fill = SolidColor(Color.Black), fillAlpha = 1.0f, strokeAlpha = 1.0f, pathFillType = PathFillType.NonZero) {
            moveTo(4.0f, 12.0f)
            lineToRelative(1.41f, 1.41f)
            lineTo(11.0f, 7.83f)
            verticalLineTo(20.0f)
            horizontalLineToRelative(2.0f)
            verticalLineTo(7.83f)
            lineToRelative(5.58f, 5.59f)
            lineTo(20.0f, 12.0f)
            lineToRelative(-8.0f, -8.0f)
            lineToRelative(-8.0f, 8.0f)
            close()
        }
    }
}
// === Clear (Outlined.Clear, autoMirror=false) ===
internal val VecClear: ImageVector by lazy {
    buildMaterialVector("Outlined.Clear", false) {
        path(fill = SolidColor(Color.Black), fillAlpha = 1.0f, strokeAlpha = 1.0f, pathFillType = PathFillType.NonZero) {
            moveTo(19.0f, 6.41f)
            lineTo(17.59f, 5.0f)
            lineTo(12.0f, 10.59f)
            lineTo(6.41f, 5.0f)
            lineTo(5.0f, 6.41f)
            lineTo(10.59f, 12.0f)
            lineTo(5.0f, 17.59f)
            lineTo(6.41f, 19.0f)
            lineTo(12.0f, 13.41f)
            lineTo(17.59f, 19.0f)
            lineTo(19.0f, 17.59f)
            lineTo(13.41f, 12.0f)
            lineTo(19.0f, 6.41f)
            close()
        }
    }
}
// === Check (Outlined.Check, autoMirror=false) ===
internal val VecCheck: ImageVector by lazy {
    buildMaterialVector("Outlined.Check", false) {
        path(fill = SolidColor(Color.Black), fillAlpha = 1.0f, strokeAlpha = 1.0f, pathFillType = PathFillType.NonZero) {
            moveTo(9.0f, 16.17f)
            lineTo(4.83f, 12.0f)
            lineToRelative(-1.42f, 1.41f)
            lineTo(9.0f, 19.0f)
            lineTo(21.0f, 7.0f)
            lineToRelative(-1.41f, -1.41f)
            lineTo(9.0f, 16.17f)
            close()
        }
    }
}
// === ToolCalendar (Outlined.CalendarToday, autoMirror=false) ===
internal val VecToolCalendar: ImageVector by lazy {
    buildMaterialVector("Outlined.CalendarToday", false) {
        path(fill = SolidColor(Color.Black), fillAlpha = 1.0f, strokeAlpha = 1.0f, pathFillType = PathFillType.NonZero) {
            moveTo(20.0f, 3.0f)
            horizontalLineToRelative(-1.0f)
            lineTo(19.0f, 1.0f)
            horizontalLineToRelative(-2.0f)
            verticalLineToRelative(2.0f)
            lineTo(7.0f, 3.0f)
            lineTo(7.0f, 1.0f)
            lineTo(5.0f, 1.0f)
            verticalLineToRelative(2.0f)
            lineTo(4.0f, 3.0f)
            curveToRelative(-1.1f, 0.0f, -2.0f, 0.9f, -2.0f, 2.0f)
            verticalLineToRelative(16.0f)
            curveToRelative(0.0f, 1.1f, 0.9f, 2.0f, 2.0f, 2.0f)
            horizontalLineToRelative(16.0f)
            curveToRelative(1.1f, 0.0f, 2.0f, -0.9f, 2.0f, -2.0f)
            lineTo(22.0f, 5.0f)
            curveToRelative(0.0f, -1.1f, -0.9f, -2.0f, -2.0f, -2.0f)
            close()
            moveTo(20.0f, 21.0f)
            lineTo(4.0f, 21.0f)
            lineTo(4.0f, 10.0f)
            horizontalLineToRelative(16.0f)
            verticalLineToRelative(11.0f)
            close()
            moveTo(20.0f, 8.0f)
            lineTo(4.0f, 8.0f)
            lineTo(4.0f, 5.0f)
            horizontalLineToRelative(16.0f)
            verticalLineToRelative(3.0f)
            close()
        }
    }
}
// === ToolTimer (Outlined.Timer, autoMirror=false) ===
internal val VecToolTimer: ImageVector by lazy {
    buildMaterialVector("Outlined.Timer", false) {
        path(fill = SolidColor(Color.Black), fillAlpha = 1.0f, strokeAlpha = 1.0f, pathFillType = PathFillType.NonZero) {
            moveTo(15.0f, 1.0f)
            horizontalLineTo(9.0f)
            verticalLineToRelative(2.0f)
            horizontalLineToRelative(6.0f)
            verticalLineTo(1.0f)
            close()
            moveTo(11.0f, 14.0f)
            horizontalLineToRelative(2.0f)
            verticalLineTo(8.0f)
            horizontalLineToRelative(-2.0f)
            verticalLineTo(14.0f)
            close()
            moveTo(19.03f, 7.39f)
            lineToRelative(1.42f, -1.42f)
            curveToRelative(-0.43f, -0.51f, -0.9f, -0.99f, -1.41f, -1.41f)
            lineToRelative(-1.42f, 1.42f)
            curveTo(16.07f, 4.74f, 14.12f, 4.0f, 12.0f, 4.0f)
            curveToRelative(-4.97f, 0.0f, -9.0f, 4.03f, -9.0f, 9.0f)
            reflectiveCurveToRelative(4.02f, 9.0f, 9.0f, 9.0f)
            reflectiveCurveToRelative(9.0f, -4.03f, 9.0f, -9.0f)
            curveTo(21.0f, 10.88f, 20.26f, 8.93f, 19.03f, 7.39f)
            close()
            moveTo(12.0f, 20.0f)
            curveToRelative(-3.87f, 0.0f, -7.0f, -3.13f, -7.0f, -7.0f)
            reflectiveCurveToRelative(3.13f, -7.0f, 7.0f, -7.0f)
            reflectiveCurveToRelative(7.0f, 3.13f, 7.0f, 7.0f)
            reflectiveCurveTo(15.87f, 20.0f, 12.0f, 20.0f)
            close()
        }
    }
}
// === ToolStopwatch (Outlined.Schedule, autoMirror=false) ===
internal val VecToolStopwatch: ImageVector by lazy {
    buildMaterialVector("Outlined.Schedule", false) {
        path(fill = SolidColor(Color.Black), fillAlpha = 1.0f, strokeAlpha = 1.0f, pathFillType = PathFillType.NonZero) {
            moveTo(11.99f, 2.0f)
            curveTo(6.47f, 2.0f, 2.0f, 6.48f, 2.0f, 12.0f)
            reflectiveCurveToRelative(4.47f, 10.0f, 9.99f, 10.0f)
            curveTo(17.52f, 22.0f, 22.0f, 17.52f, 22.0f, 12.0f)
            reflectiveCurveTo(17.52f, 2.0f, 11.99f, 2.0f)
            close()
            moveTo(12.0f, 20.0f)
            curveToRelative(-4.42f, 0.0f, -8.0f, -3.58f, -8.0f, -8.0f)
            reflectiveCurveToRelative(3.58f, -8.0f, 8.0f, -8.0f)
            reflectiveCurveToRelative(8.0f, 3.58f, 8.0f, 8.0f)
            reflectiveCurveToRelative(-3.58f, 8.0f, -8.0f, 8.0f)
            close()
            moveTo(12.5f, 7.0f)
            lineTo(11.0f, 7.0f)
            verticalLineToRelative(6.0f)
            lineToRelative(5.25f, 3.15f)
            lineToRelative(0.75f, -1.23f)
            lineToRelative(-4.5f, -2.67f)
            close()
        }
    }
}
// === ToolHabits (Outlined.CheckCircle, autoMirror=false) ===
internal val VecToolHabits: ImageVector by lazy {
    buildMaterialVector("Outlined.CheckCircle", false) {
        path(fill = SolidColor(Color.Black), fillAlpha = 1.0f, strokeAlpha = 1.0f, pathFillType = PathFillType.NonZero) {
            moveTo(12.0f, 2.0f)
            curveTo(6.48f, 2.0f, 2.0f, 6.48f, 2.0f, 12.0f)
            reflectiveCurveToRelative(4.48f, 10.0f, 10.0f, 10.0f)
            reflectiveCurveToRelative(10.0f, -4.48f, 10.0f, -10.0f)
            reflectiveCurveTo(17.52f, 2.0f, 12.0f, 2.0f)
            close()
            moveTo(12.0f, 20.0f)
            curveToRelative(-4.41f, 0.0f, -8.0f, -3.59f, -8.0f, -8.0f)
            reflectiveCurveToRelative(3.59f, -8.0f, 8.0f, -8.0f)
            reflectiveCurveToRelative(8.0f, 3.59f, 8.0f, 8.0f)
            reflectiveCurveToRelative(-3.59f, 8.0f, -8.0f, 8.0f)
            close()
            moveTo(16.59f, 7.58f)
            lineTo(10.0f, 14.17f)
            lineToRelative(-2.59f, -2.58f)
            lineTo(6.0f, 13.0f)
            lineToRelative(4.0f, 4.0f)
            lineToRelative(8.0f, -8.0f)
            close()
        }
    }
}
// === Settings (Outlined.Settings, autoMirror=false) ===
internal val VecSettings: ImageVector by lazy {
    buildMaterialVector("Outlined.Settings", false) {
        path(fill = SolidColor(Color.Black), fillAlpha = 1.0f, strokeAlpha = 1.0f, pathFillType = PathFillType.NonZero) {
            moveTo(19.43f, 12.98f)
            curveToRelative(0.04f, -0.32f, 0.07f, -0.64f, 0.07f, -0.98f)
            curveToRelative(0.0f, -0.34f, -0.03f, -0.66f, -0.07f, -0.98f)
            lineToRelative(2.11f, -1.65f)
            curveToRelative(0.19f, -0.15f, 0.24f, -0.42f, 0.12f, -0.64f)
            lineToRelative(-2.0f, -3.46f)
            curveToRelative(-0.09f, -0.16f, -0.26f, -0.25f, -0.44f, -0.25f)
            curveToRelative(-0.06f, 0.0f, -0.12f, 0.01f, -0.17f, 0.03f)
            lineToRelative(-2.49f, 1.0f)
            curveToRelative(-0.52f, -0.4f, -1.08f, -0.73f, -1.69f, -0.98f)
            lineToRelative(-0.38f, -2.65f)
            curveTo(14.46f, 2.18f, 14.25f, 2.0f, 14.0f, 2.0f)
            horizontalLineToRelative(-4.0f)
            curveToRelative(-0.25f, 0.0f, -0.46f, 0.18f, -0.49f, 0.42f)
            lineToRelative(-0.38f, 2.65f)
            curveToRelative(-0.61f, 0.25f, -1.17f, 0.59f, -1.69f, 0.98f)
            lineToRelative(-2.49f, -1.0f)
            curveToRelative(-0.06f, -0.02f, -0.12f, -0.03f, -0.18f, -0.03f)
            curveToRelative(-0.17f, 0.0f, -0.34f, 0.09f, -0.43f, 0.25f)
            lineToRelative(-2.0f, 3.46f)
            curveToRelative(-0.13f, 0.22f, -0.07f, 0.49f, 0.12f, 0.64f)
            lineToRelative(2.11f, 1.65f)
            curveToRelative(-0.04f, 0.32f, -0.07f, 0.65f, -0.07f, 0.98f)
            curveToRelative(0.0f, 0.33f, 0.03f, 0.66f, 0.07f, 0.98f)
            lineToRelative(-2.11f, 1.65f)
            curveToRelative(-0.19f, 0.15f, -0.24f, 0.42f, -0.12f, 0.64f)
            lineToRelative(2.0f, 3.46f)
            curveToRelative(0.09f, 0.16f, 0.26f, 0.25f, 0.44f, 0.25f)
            curveToRelative(0.06f, 0.0f, 0.12f, -0.01f, 0.17f, -0.03f)
            lineToRelative(2.49f, -1.0f)
            curveToRelative(0.52f, 0.4f, 1.08f, 0.73f, 1.69f, 0.98f)
            lineToRelative(0.38f, 2.65f)
            curveToRelative(0.03f, 0.24f, 0.24f, 0.42f, 0.49f, 0.42f)
            horizontalLineToRelative(4.0f)
            curveToRelative(0.25f, 0.0f, 0.46f, -0.18f, 0.49f, -0.42f)
            lineToRelative(0.38f, -2.65f)
            curveToRelative(0.61f, -0.25f, 1.17f, -0.59f, 1.69f, -0.98f)
            lineToRelative(2.49f, 1.0f)
            curveToRelative(0.06f, 0.02f, 0.12f, 0.03f, 0.18f, 0.03f)
            curveToRelative(0.17f, 0.0f, 0.34f, -0.09f, 0.43f, -0.25f)
            lineToRelative(2.0f, -3.46f)
            curveToRelative(0.12f, -0.22f, 0.07f, -0.49f, -0.12f, -0.64f)
            lineToRelative(-2.11f, -1.65f)
            close()
            moveTo(17.45f, 11.27f)
            curveToRelative(0.04f, 0.31f, 0.05f, 0.52f, 0.05f, 0.73f)
            curveToRelative(0.0f, 0.21f, -0.02f, 0.43f, -0.05f, 0.73f)
            lineToRelative(-0.14f, 1.13f)
            lineToRelative(0.89f, 0.7f)
            lineToRelative(1.08f, 0.84f)
            lineToRelative(-0.7f, 1.21f)
            lineToRelative(-1.27f, -0.51f)
            lineToRelative(-1.04f, -0.42f)
            lineToRelative(-0.9f, 0.68f)
            curveToRelative(-0.43f, 0.32f, -0.84f, 0.56f, -1.25f, 0.73f)
            lineToRelative(-1.06f, 0.43f)
            lineToRelative(-0.16f, 1.13f)
            lineToRelative(-0.2f, 1.35f)
            horizontalLineToRelative(-1.4f)
            lineToRelative(-0.19f, -1.35f)
            lineToRelative(-0.16f, -1.13f)
            lineToRelative(-1.06f, -0.43f)
            curveToRelative(-0.43f, -0.18f, -0.83f, -0.41f, -1.23f, -0.71f)
            lineToRelative(-0.91f, -0.7f)
            lineToRelative(-1.06f, 0.43f)
            lineToRelative(-1.27f, 0.51f)
            lineToRelative(-0.7f, -1.21f)
            lineToRelative(1.08f, -0.84f)
            lineToRelative(0.89f, -0.7f)
            lineToRelative(-0.14f, -1.13f)
            curveToRelative(-0.03f, -0.31f, -0.05f, -0.54f, -0.05f, -0.74f)
            reflectiveCurveToRelative(0.02f, -0.43f, 0.05f, -0.73f)
            lineToRelative(0.14f, -1.13f)
            lineToRelative(-0.89f, -0.7f)
            lineToRelative(-1.08f, -0.84f)
            lineToRelative(0.7f, -1.21f)
            lineToRelative(1.27f, 0.51f)
            lineToRelative(1.04f, 0.42f)
            lineToRelative(0.9f, -0.68f)
            curveToRelative(0.43f, -0.32f, 0.84f, -0.56f, 1.25f, -0.73f)
            lineToRelative(1.06f, -0.43f)
            lineToRelative(0.16f, -1.13f)
            lineToRelative(0.2f, -1.35f)
            horizontalLineToRelative(1.39f)
            lineToRelative(0.19f, 1.35f)
            lineToRelative(0.16f, 1.13f)
            lineToRelative(1.06f, 0.43f)
            curveToRelative(0.43f, 0.18f, 0.83f, 0.41f, 1.23f, 0.71f)
            lineToRelative(0.91f, 0.7f)
            lineToRelative(1.06f, -0.43f)
            lineToRelative(1.27f, -0.51f)
            lineToRelative(0.7f, 1.21f)
            lineToRelative(-1.07f, 0.85f)
            lineToRelative(-0.89f, 0.7f)
            lineToRelative(0.14f, 1.13f)
            close()
            moveTo(12.0f, 8.0f)
            curveToRelative(-2.21f, 0.0f, -4.0f, 1.79f, -4.0f, 4.0f)
            reflectiveCurveToRelative(1.79f, 4.0f, 4.0f, 4.0f)
            reflectiveCurveToRelative(4.0f, -1.79f, 4.0f, -4.0f)
            reflectiveCurveToRelative(-1.79f, -4.0f, -4.0f, -4.0f)
            close()
            moveTo(12.0f, 14.0f)
            curveToRelative(-1.1f, 0.0f, -2.0f, -0.9f, -2.0f, -2.0f)
            reflectiveCurveToRelative(0.9f, -2.0f, 2.0f, -2.0f)
            reflectiveCurveToRelative(2.0f, 0.9f, 2.0f, 2.0f)
            reflectiveCurveToRelative(-0.9f, 2.0f, -2.0f, 2.0f)
            close()
        }
    }
}
// === Today (Outlined.Today, autoMirror=false) ===
internal val VecToday: ImageVector by lazy {
    buildMaterialVector("Outlined.Today", false) {
        path(fill = SolidColor(Color.Black), fillAlpha = 1.0f, strokeAlpha = 1.0f, pathFillType = PathFillType.NonZero) {
            moveTo(19.0f, 3.0f)
            horizontalLineToRelative(-1.0f)
            lineTo(18.0f, 1.0f)
            horizontalLineToRelative(-2.0f)
            verticalLineToRelative(2.0f)
            lineTo(8.0f, 3.0f)
            lineTo(8.0f, 1.0f)
            lineTo(6.0f, 1.0f)
            verticalLineToRelative(2.0f)
            lineTo(5.0f, 3.0f)
            curveToRelative(-1.11f, 0.0f, -2.0f, 0.9f, -2.0f, 2.0f)
            verticalLineToRelative(14.0f)
            curveToRelative(0.0f, 1.1f, 0.89f, 2.0f, 2.0f, 2.0f)
            horizontalLineToRelative(14.0f)
            curveToRelative(1.1f, 0.0f, 2.0f, -0.9f, 2.0f, -2.0f)
            lineTo(21.0f, 5.0f)
            curveToRelative(0.0f, -1.1f, -0.9f, -2.0f, -2.0f, -2.0f)
            close()
            moveTo(19.0f, 19.0f)
            lineTo(5.0f, 19.0f)
            lineTo(5.0f, 9.0f)
            horizontalLineToRelative(14.0f)
            verticalLineToRelative(10.0f)
            close()
            moveTo(19.0f, 7.0f)
            lineTo(5.0f, 7.0f)
            lineTo(5.0f, 5.0f)
            horizontalLineToRelative(14.0f)
            verticalLineToRelative(2.0f)
            close()
            moveTo(7.0f, 11.0f)
            horizontalLineToRelative(5.0f)
            verticalLineToRelative(5.0f)
            lineTo(7.0f, 16.0f)
            close()
        }
    }
}
// === DateRange (Outlined.DateRange, autoMirror=false) ===
internal val VecDateRange: ImageVector by lazy {
    buildMaterialVector("Outlined.DateRange", false) {
        path(fill = SolidColor(Color.Black), fillAlpha = 1.0f, strokeAlpha = 1.0f, pathFillType = PathFillType.NonZero) {
            moveTo(7.0f, 11.0f)
            horizontalLineToRelative(2.0f)
            verticalLineToRelative(2.0f)
            lineTo(7.0f, 13.0f)
            verticalLineToRelative(-2.0f)
            close()
            moveTo(21.0f, 6.0f)
            verticalLineToRelative(14.0f)
            curveToRelative(0.0f, 1.1f, -0.9f, 2.0f, -2.0f, 2.0f)
            lineTo(5.0f, 22.0f)
            curveToRelative(-1.11f, 0.0f, -2.0f, -0.9f, -2.0f, -2.0f)
            lineToRelative(0.01f, -14.0f)
            curveToRelative(0.0f, -1.1f, 0.88f, -2.0f, 1.99f, -2.0f)
            horizontalLineToRelative(1.0f)
            lineTo(6.0f, 2.0f)
            horizontalLineToRelative(2.0f)
            verticalLineToRelative(2.0f)
            horizontalLineToRelative(8.0f)
            lineTo(16.0f, 2.0f)
            horizontalLineToRelative(2.0f)
            verticalLineToRelative(2.0f)
            horizontalLineToRelative(1.0f)
            curveToRelative(1.1f, 0.0f, 2.0f, 0.9f, 2.0f, 2.0f)
            close()
            moveTo(5.0f, 8.0f)
            horizontalLineToRelative(14.0f)
            lineTo(19.0f, 6.0f)
            lineTo(5.0f, 6.0f)
            verticalLineToRelative(2.0f)
            close()
            moveTo(19.0f, 20.0f)
            lineTo(19.0f, 10.0f)
            lineTo(5.0f, 10.0f)
            verticalLineToRelative(10.0f)
            horizontalLineToRelative(14.0f)
            close()
            moveTo(15.0f, 13.0f)
            horizontalLineToRelative(2.0f)
            verticalLineToRelative(-2.0f)
            horizontalLineToRelative(-2.0f)
            verticalLineToRelative(2.0f)
            close()
            moveTo(11.0f, 13.0f)
            horizontalLineToRelative(2.0f)
            verticalLineToRelative(-2.0f)
            horizontalLineToRelative(-2.0f)
            verticalLineToRelative(2.0f)
            close()
        }
    }
}
// === Repeat (Outlined.Repeat, autoMirror=false) ===
internal val VecRepeat: ImageVector by lazy {
    buildMaterialVector("Outlined.Repeat", false) {
        path(fill = SolidColor(Color.Black), fillAlpha = 1.0f, strokeAlpha = 1.0f, pathFillType = PathFillType.NonZero) {
            moveTo(7.0f, 7.0f)
            horizontalLineToRelative(10.0f)
            verticalLineToRelative(3.0f)
            lineToRelative(4.0f, -4.0f)
            lineToRelative(-4.0f, -4.0f)
            verticalLineToRelative(3.0f)
            lineTo(5.0f, 5.0f)
            verticalLineToRelative(6.0f)
            horizontalLineToRelative(2.0f)
            lineTo(7.0f, 7.0f)
            close()
            moveTo(17.0f, 17.0f)
            lineTo(7.0f, 17.0f)
            verticalLineToRelative(-3.0f)
            lineToRelative(-4.0f, 4.0f)
            lineToRelative(4.0f, 4.0f)
            verticalLineToRelative(-3.0f)
            horizontalLineToRelative(12.0f)
            verticalLineToRelative(-6.0f)
            horizontalLineToRelative(-2.0f)
            verticalLineToRelative(4.0f)
            close()
        }
    }
}
// === Add (Outlined.Add, autoMirror=false) ===
internal val VecAdd: ImageVector by lazy {
    buildMaterialVector("Outlined.Add", false) {
        path(fill = SolidColor(Color.Black), fillAlpha = 1.0f, strokeAlpha = 1.0f, pathFillType = PathFillType.NonZero) {
            moveTo(19.0f, 13.0f)
            horizontalLineToRelative(-6.0f)
            verticalLineToRelative(6.0f)
            horizontalLineToRelative(-2.0f)
            verticalLineToRelative(-6.0f)
            horizontalLineTo(5.0f)
            verticalLineToRelative(-2.0f)
            horizontalLineToRelative(6.0f)
            verticalLineTo(5.0f)
            horizontalLineToRelative(2.0f)
            verticalLineToRelative(6.0f)
            horizontalLineToRelative(6.0f)
            verticalLineToRelative(2.0f)
            close()
        }
    }
}
// === Remove (Outlined.Remove, autoMirror=false) ===
internal val VecRemove: ImageVector by lazy {
    buildMaterialVector("Outlined.Remove", false) {
        path(fill = SolidColor(Color.Black), fillAlpha = 1.0f, strokeAlpha = 1.0f, pathFillType = PathFillType.NonZero) {
            moveTo(19.0f, 13.0f)
            horizontalLineTo(5.0f)
            verticalLineToRelative(-2.0f)
            horizontalLineToRelative(14.0f)
            verticalLineToRelative(2.0f)
            close()
        }
    }
}
// === DeleteOutline (Outlined.DeleteOutline, autoMirror=false) ===
internal val VecDeleteOutline: ImageVector by lazy {
    buildMaterialVector("Outlined.DeleteOutline", false) {
        path(fill = SolidColor(Color.Black), fillAlpha = 1.0f, strokeAlpha = 1.0f, pathFillType = PathFillType.NonZero) {
            moveTo(6.0f, 19.0f)
            curveToRelative(0.0f, 1.1f, 0.9f, 2.0f, 2.0f, 2.0f)
            horizontalLineToRelative(8.0f)
            curveToRelative(1.1f, 0.0f, 2.0f, -0.9f, 2.0f, -2.0f)
            lineTo(18.0f, 7.0f)
            lineTo(6.0f, 7.0f)
            verticalLineToRelative(12.0f)
            close()
            moveTo(8.0f, 9.0f)
            horizontalLineToRelative(8.0f)
            verticalLineToRelative(10.0f)
            lineTo(8.0f, 19.0f)
            lineTo(8.0f, 9.0f)
            close()
            moveTo(15.5f, 4.0f)
            lineToRelative(-1.0f, -1.0f)
            horizontalLineToRelative(-5.0f)
            lineToRelative(-1.0f, 1.0f)
            lineTo(5.0f, 4.0f)
            verticalLineToRelative(2.0f)
            horizontalLineToRelative(14.0f)
            lineTo(19.0f, 4.0f)
            horizontalLineToRelative(-3.5f)
            close()
        }
    }
}
// === NotificationsActive (Outlined.NotificationsActive, autoMirror=false) ===
internal val VecNotificationsActive: ImageVector by lazy {
    buildMaterialVector("Outlined.NotificationsActive", false) {
        path(fill = SolidColor(Color.Black), fillAlpha = 1.0f, strokeAlpha = 1.0f, pathFillType = PathFillType.NonZero) {
            moveTo(12.0f, 22.0f)
            curveToRelative(1.1f, 0.0f, 2.0f, -0.9f, 2.0f, -2.0f)
            horizontalLineToRelative(-4.0f)
            curveToRelative(0.0f, 1.1f, 0.9f, 2.0f, 2.0f, 2.0f)
            close()
            moveTo(18.0f, 16.0f)
            verticalLineToRelative(-5.0f)
            curveToRelative(0.0f, -3.07f, -1.63f, -5.64f, -4.5f, -6.32f)
            lineTo(13.5f, 4.0f)
            curveToRelative(0.0f, -0.83f, -0.67f, -1.5f, -1.5f, -1.5f)
            reflectiveCurveToRelative(-1.5f, 0.67f, -1.5f, 1.5f)
            verticalLineToRelative(0.68f)
            curveTo(7.64f, 5.36f, 6.0f, 7.92f, 6.0f, 11.0f)
            verticalLineToRelative(5.0f)
            lineToRelative(-2.0f, 2.0f)
            verticalLineToRelative(1.0f)
            horizontalLineToRelative(16.0f)
            verticalLineToRelative(-1.0f)
            lineToRelative(-2.0f, -2.0f)
            close()
            moveTo(16.0f, 17.0f)
            lineTo(8.0f, 17.0f)
            verticalLineToRelative(-6.0f)
            curveToRelative(0.0f, -2.48f, 1.51f, -4.5f, 4.0f, -4.5f)
            reflectiveCurveToRelative(4.0f, 2.02f, 4.0f, 4.5f)
            verticalLineToRelative(6.0f)
            close()
            moveTo(7.58f, 4.08f)
            lineTo(6.15f, 2.65f)
            curveTo(3.75f, 4.48f, 2.17f, 7.3f, 2.03f, 10.5f)
            horizontalLineToRelative(2.0f)
            curveToRelative(0.15f, -2.65f, 1.51f, -4.97f, 3.55f, -6.42f)
            close()
            moveTo(19.97f, 10.5f)
            horizontalLineToRelative(2.0f)
            curveToRelative(-0.15f, -3.2f, -1.73f, -6.02f, -4.12f, -7.85f)
            lineToRelative(-1.42f, 1.43f)
            curveToRelative(2.02f, 1.45f, 3.39f, 3.77f, 3.54f, 6.42f)
            close()
        }
    }
}
// === NotificationsNone (Outlined.NotificationsNone, autoMirror=false) ===
internal val VecNotificationsNone: ImageVector by lazy {
    buildMaterialVector("Outlined.NotificationsNone", false) {
        path(fill = SolidColor(Color.Black), fillAlpha = 1.0f, strokeAlpha = 1.0f, pathFillType = PathFillType.NonZero) {
            moveTo(12.0f, 22.0f)
            curveToRelative(1.1f, 0.0f, 2.0f, -0.9f, 2.0f, -2.0f)
            horizontalLineToRelative(-4.0f)
            curveToRelative(0.0f, 1.1f, 0.9f, 2.0f, 2.0f, 2.0f)
            close()
            moveTo(18.0f, 16.0f)
            verticalLineToRelative(-5.0f)
            curveToRelative(0.0f, -3.07f, -1.63f, -5.64f, -4.5f, -6.32f)
            lineTo(13.5f, 4.0f)
            curveToRelative(0.0f, -0.83f, -0.67f, -1.5f, -1.5f, -1.5f)
            reflectiveCurveToRelative(-1.5f, 0.67f, -1.5f, 1.5f)
            verticalLineToRelative(0.68f)
            curveTo(7.64f, 5.36f, 6.0f, 7.92f, 6.0f, 11.0f)
            verticalLineToRelative(5.0f)
            lineToRelative(-2.0f, 2.0f)
            verticalLineToRelative(1.0f)
            horizontalLineToRelative(16.0f)
            verticalLineToRelative(-1.0f)
            lineToRelative(-2.0f, -2.0f)
            close()
            moveTo(16.0f, 17.0f)
            lineTo(8.0f, 17.0f)
            verticalLineToRelative(-6.0f)
            curveToRelative(0.0f, -2.48f, 1.51f, -4.5f, 4.0f, -4.5f)
            reflectiveCurveToRelative(4.0f, 2.02f, 4.0f, 4.5f)
            verticalLineToRelative(6.0f)
            close()
        }
    }
}
// === AddAPhoto (Outlined.AddAPhoto, autoMirror=false) ===
internal val VecAddAPhoto: ImageVector by lazy {
    buildMaterialVector("Outlined.AddAPhoto", false) {
        path(fill = SolidColor(Color.Black), fillAlpha = 1.0f, strokeAlpha = 1.0f, pathFillType = PathFillType.NonZero) {
            moveTo(21.0f, 6.0f)
            horizontalLineToRelative(-3.17f)
            lineTo(16.0f, 4.0f)
            horizontalLineToRelative(-6.0f)
            verticalLineToRelative(2.0f)
            horizontalLineToRelative(5.12f)
            lineToRelative(1.83f, 2.0f)
            lineTo(21.0f, 8.0f)
            verticalLineToRelative(12.0f)
            lineTo(5.0f, 20.0f)
            verticalLineToRelative(-9.0f)
            lineTo(3.0f, 11.0f)
            verticalLineToRelative(9.0f)
            curveToRelative(0.0f, 1.1f, 0.9f, 2.0f, 2.0f, 2.0f)
            horizontalLineToRelative(16.0f)
            curveToRelative(1.1f, 0.0f, 2.0f, -0.9f, 2.0f, -2.0f)
            lineTo(23.0f, 8.0f)
            curveToRelative(0.0f, -1.1f, -0.9f, -2.0f, -2.0f, -2.0f)
            close()
            moveTo(8.0f, 14.0f)
            curveToRelative(0.0f, 2.76f, 2.24f, 5.0f, 5.0f, 5.0f)
            reflectiveCurveToRelative(5.0f, -2.24f, 5.0f, -5.0f)
            reflectiveCurveToRelative(-2.24f, -5.0f, -5.0f, -5.0f)
            reflectiveCurveToRelative(-5.0f, 2.24f, -5.0f, 5.0f)
            close()
            moveTo(13.0f, 11.0f)
            curveToRelative(1.65f, 0.0f, 3.0f, 1.35f, 3.0f, 3.0f)
            reflectiveCurveToRelative(-1.35f, 3.0f, -3.0f, 3.0f)
            reflectiveCurveToRelative(-3.0f, -1.35f, -3.0f, -3.0f)
            reflectiveCurveToRelative(1.35f, -3.0f, 3.0f, -3.0f)
            close()
            moveTo(5.0f, 6.0f)
            horizontalLineToRelative(3.0f)
            lineTo(8.0f, 4.0f)
            lineTo(5.0f, 4.0f)
            lineTo(5.0f, 1.0f)
            lineTo(3.0f, 1.0f)
            verticalLineToRelative(3.0f)
            lineTo(0.0f, 4.0f)
            verticalLineToRelative(2.0f)
            horizontalLineToRelative(3.0f)
            verticalLineToRelative(3.0f)
            horizontalLineToRelative(2.0f)
            close()
        }
    }
}
// === Image (Outlined.Image, autoMirror=false) ===
internal val VecImage: ImageVector by lazy {
    buildMaterialVector("Outlined.Image", false) {
        path(fill = SolidColor(Color.Black), fillAlpha = 1.0f, strokeAlpha = 1.0f, pathFillType = PathFillType.NonZero) {
            moveTo(19.0f, 5.0f)
            verticalLineToRelative(14.0f)
            lineTo(5.0f, 19.0f)
            lineTo(5.0f, 5.0f)
            horizontalLineToRelative(14.0f)
            moveToRelative(0.0f, -2.0f)
            lineTo(5.0f, 3.0f)
            curveToRelative(-1.1f, 0.0f, -2.0f, 0.9f, -2.0f, 2.0f)
            verticalLineToRelative(14.0f)
            curveToRelative(0.0f, 1.1f, 0.9f, 2.0f, 2.0f, 2.0f)
            horizontalLineToRelative(14.0f)
            curveToRelative(1.1f, 0.0f, 2.0f, -0.9f, 2.0f, -2.0f)
            lineTo(21.0f, 5.0f)
            curveToRelative(0.0f, -1.1f, -0.9f, -2.0f, -2.0f, -2.0f)
            close()
            moveTo(14.14f, 11.86f)
            lineToRelative(-3.0f, 3.87f)
            lineTo(9.0f, 13.14f)
            lineTo(6.0f, 17.0f)
            horizontalLineToRelative(12.0f)
            lineToRelative(-3.86f, -5.14f)
            close()
        }
    }
}
// === VolumeUp (AutoMirrored.Outlined.VolumeUp, autoMirror=true) ===
internal val VecVolumeUp: ImageVector by lazy {
    buildMaterialVector("AutoMirrored.Outlined.VolumeUp", true) {
        path(fill = SolidColor(Color.Black), fillAlpha = 1.0f, strokeAlpha = 1.0f, pathFillType = PathFillType.NonZero) {
            moveTo(3.0f, 9.0f)
            verticalLineToRelative(6.0f)
            horizontalLineToRelative(4.0f)
            lineToRelative(5.0f, 5.0f)
            lineTo(12.0f, 4.0f)
            lineTo(7.0f, 9.0f)
            lineTo(3.0f, 9.0f)
            close()
            moveTo(10.0f, 8.83f)
            verticalLineToRelative(6.34f)
            lineTo(7.83f, 13.0f)
            lineTo(5.0f, 13.0f)
            verticalLineToRelative(-2.0f)
            horizontalLineToRelative(2.83f)
            lineTo(10.0f, 8.83f)
            close()
            moveTo(16.5f, 12.0f)
            curveToRelative(0.0f, -1.77f, -1.02f, -3.29f, -2.5f, -4.03f)
            verticalLineToRelative(8.05f)
            curveToRelative(1.48f, -0.73f, 2.5f, -2.25f, 2.5f, -4.02f)
            close()
            moveTo(14.0f, 3.23f)
            verticalLineToRelative(2.06f)
            curveToRelative(2.89f, 0.86f, 5.0f, 3.54f, 5.0f, 6.71f)
            reflectiveCurveToRelative(-2.11f, 5.85f, -5.0f, 6.71f)
            verticalLineToRelative(2.06f)
            curveToRelative(4.01f, -0.91f, 7.0f, -4.49f, 7.0f, -8.77f)
            curveToRelative(0.0f, -4.28f, -2.99f, -7.86f, -7.0f, -8.77f)
            close()
        }
    }
}
// === VolumeOff (AutoMirrored.Outlined.VolumeOff, autoMirror=true) ===
internal val VecVolumeOff: ImageVector by lazy {
    buildMaterialVector("AutoMirrored.Outlined.VolumeOff", true) {
        path(fill = SolidColor(Color.Black), fillAlpha = 1.0f, strokeAlpha = 1.0f, pathFillType = PathFillType.NonZero) {
            moveTo(4.34f, 2.93f)
            lineTo(2.93f, 4.34f)
            lineTo(7.29f, 8.7f)
            lineTo(7.0f, 9.0f)
            lineTo(3.0f, 9.0f)
            verticalLineToRelative(6.0f)
            horizontalLineToRelative(4.0f)
            lineToRelative(5.0f, 5.0f)
            verticalLineToRelative(-6.59f)
            lineToRelative(4.18f, 4.18f)
            curveToRelative(-0.65f, 0.49f, -1.38f, 0.88f, -2.18f, 1.11f)
            verticalLineToRelative(2.06f)
            curveToRelative(1.34f, -0.3f, 2.57f, -0.92f, 3.61f, -1.75f)
            lineToRelative(2.05f, 2.05f)
            lineToRelative(1.41f, -1.41f)
            lineTo(4.34f, 2.93f)
            close()
            moveTo(10.0f, 15.17f)
            lineTo(7.83f, 13.0f)
            lineTo(5.0f, 13.0f)
            verticalLineToRelative(-2.0f)
            horizontalLineToRelative(2.83f)
            lineToRelative(0.88f, -0.88f)
            lineTo(10.0f, 11.41f)
            verticalLineToRelative(3.76f)
            close()
            moveTo(19.0f, 12.0f)
            curveToRelative(0.0f, 0.82f, -0.15f, 1.61f, -0.41f, 2.34f)
            lineToRelative(1.53f, 1.53f)
            curveToRelative(0.56f, -1.17f, 0.88f, -2.48f, 0.88f, -3.87f)
            curveToRelative(0.0f, -4.28f, -2.99f, -7.86f, -7.0f, -8.77f)
            verticalLineToRelative(2.06f)
            curveToRelative(2.89f, 0.86f, 5.0f, 3.54f, 5.0f, 6.71f)
            close()
            moveTo(12.0f, 4.0f)
            lineToRelative(-1.88f, 1.88f)
            lineTo(12.0f, 7.76f)
            close()
            moveTo(16.5f, 12.0f)
            curveToRelative(0.0f, -1.77f, -1.02f, -3.29f, -2.5f, -4.03f)
            verticalLineToRelative(1.79f)
            lineToRelative(2.48f, 2.48f)
            curveToRelative(0.01f, -0.08f, 0.02f, -0.16f, 0.02f, -0.24f)
            close()
        }
    }
}
// === Keyboard (Outlined.Keyboard, autoMirror=false) ===
internal val VecKeyboard: ImageVector by lazy {
    buildMaterialVector("Outlined.Keyboard", false) {
        path(fill = SolidColor(Color.Black), fillAlpha = 1.0f, strokeAlpha = 1.0f, pathFillType = PathFillType.NonZero) {
            moveTo(20.0f, 7.0f)
            verticalLineToRelative(10.0f)
            lineTo(4.0f, 17.0f)
            lineTo(4.0f, 7.0f)
            horizontalLineToRelative(16.0f)
            moveToRelative(0.0f, -2.0f)
            lineTo(4.0f, 5.0f)
            curveToRelative(-1.1f, 0.0f, -1.99f, 0.9f, -1.99f, 2.0f)
            lineTo(2.0f, 17.0f)
            curveToRelative(0.0f, 1.1f, 0.9f, 2.0f, 2.0f, 2.0f)
            horizontalLineToRelative(16.0f)
            curveToRelative(1.1f, 0.0f, 2.0f, -0.9f, 2.0f, -2.0f)
            lineTo(22.0f, 7.0f)
            curveToRelative(0.0f, -1.1f, -0.9f, -2.0f, -2.0f, -2.0f)
            close()
            moveTo(11.0f, 8.0f)
            horizontalLineToRelative(2.0f)
            verticalLineToRelative(2.0f)
            horizontalLineToRelative(-2.0f)
            close()
            moveTo(11.0f, 11.0f)
            horizontalLineToRelative(2.0f)
            verticalLineToRelative(2.0f)
            horizontalLineToRelative(-2.0f)
            close()
            moveTo(8.0f, 8.0f)
            horizontalLineToRelative(2.0f)
            verticalLineToRelative(2.0f)
            lineTo(8.0f, 10.0f)
            close()
            moveTo(8.0f, 11.0f)
            horizontalLineToRelative(2.0f)
            verticalLineToRelative(2.0f)
            lineTo(8.0f, 13.0f)
            close()
            moveTo(5.0f, 11.0f)
            horizontalLineToRelative(2.0f)
            verticalLineToRelative(2.0f)
            lineTo(5.0f, 13.0f)
            close()
            moveTo(5.0f, 8.0f)
            horizontalLineToRelative(2.0f)
            verticalLineToRelative(2.0f)
            lineTo(5.0f, 10.0f)
            close()
            moveTo(8.0f, 14.0f)
            horizontalLineToRelative(8.0f)
            verticalLineToRelative(2.0f)
            lineTo(8.0f, 16.0f)
            close()
            moveTo(14.0f, 11.0f)
            horizontalLineToRelative(2.0f)
            verticalLineToRelative(2.0f)
            horizontalLineToRelative(-2.0f)
            close()
            moveTo(14.0f, 8.0f)
            horizontalLineToRelative(2.0f)
            verticalLineToRelative(2.0f)
            horizontalLineToRelative(-2.0f)
            close()
            moveTo(17.0f, 11.0f)
            horizontalLineToRelative(2.0f)
            verticalLineToRelative(2.0f)
            horizontalLineToRelative(-2.0f)
            close()
            moveTo(17.0f, 8.0f)
            horizontalLineToRelative(2.0f)
            verticalLineToRelative(2.0f)
            horizontalLineToRelative(-2.0f)
            close()
        }
    }
}
// === Sync (Outlined.Sync, autoMirror=false) ===
internal val VecSync: ImageVector by lazy {
    buildMaterialVector("Outlined.Sync", false) {
        path(fill = SolidColor(Color.Black), fillAlpha = 1.0f, strokeAlpha = 1.0f, pathFillType = PathFillType.NonZero) {
            moveTo(12.0f, 4.0f)
            lineTo(12.0f, 1.0f)
            lineTo(8.0f, 5.0f)
            lineToRelative(4.0f, 4.0f)
            lineTo(12.0f, 6.0f)
            curveToRelative(3.31f, 0.0f, 6.0f, 2.69f, 6.0f, 6.0f)
            curveToRelative(0.0f, 1.01f, -0.25f, 1.97f, -0.7f, 2.8f)
            lineToRelative(1.46f, 1.46f)
            curveTo(19.54f, 15.03f, 20.0f, 13.57f, 20.0f, 12.0f)
            curveToRelative(0.0f, -4.42f, -3.58f, -8.0f, -8.0f, -8.0f)
            close()
            moveTo(12.0f, 18.0f)
            curveToRelative(-3.31f, 0.0f, -6.0f, -2.69f, -6.0f, -6.0f)
            curveToRelative(0.0f, -1.01f, 0.25f, -1.97f, 0.7f, -2.8f)
            lineTo(5.24f, 7.74f)
            curveTo(4.46f, 8.97f, 4.0f, 10.43f, 4.0f, 12.0f)
            curveToRelative(0.0f, 4.42f, 3.58f, 8.0f, 8.0f, 8.0f)
            verticalLineToRelative(3.0f)
            lineToRelative(4.0f, -4.0f)
            lineToRelative(-4.0f, -4.0f)
            verticalLineToRelative(3.0f)
            close()
        }
    }
}
// === Archive (Outlined.Archive, autoMirror=false) ===
internal val VecArchive: ImageVector by lazy {
    buildMaterialVector("Outlined.Archive", false) {
        path(fill = SolidColor(Color.Black), fillAlpha = 1.0f, strokeAlpha = 1.0f, pathFillType = PathFillType.NonZero) {
            moveTo(20.54f, 5.23f)
            lineToRelative(-1.39f, -1.68f)
            curveTo(18.88f, 3.21f, 18.47f, 3.0f, 18.0f, 3.0f)
            lineTo(6.0f, 3.0f)
            curveToRelative(-0.47f, 0.0f, -0.88f, 0.21f, -1.16f, 0.55f)
            lineTo(3.46f, 5.23f)
            curveTo(3.17f, 5.57f, 3.0f, 6.02f, 3.0f, 6.5f)
            lineTo(3.0f, 19.0f)
            curveToRelative(0.0f, 1.1f, 0.9f, 2.0f, 2.0f, 2.0f)
            horizontalLineToRelative(14.0f)
            curveToRelative(1.1f, 0.0f, 2.0f, -0.9f, 2.0f, -2.0f)
            lineTo(21.0f, 6.5f)
            curveToRelative(0.0f, -0.48f, -0.17f, -0.93f, -0.46f, -1.27f)
            close()
            moveTo(6.24f, 5.0f)
            horizontalLineToRelative(11.52f)
            lineToRelative(0.81f, 0.97f)
            lineTo(5.44f, 5.97f)
            lineToRelative(0.8f, -0.97f)
            close()
            moveTo(5.0f, 19.0f)
            lineTo(5.0f, 8.0f)
            horizontalLineToRelative(14.0f)
            verticalLineToRelative(11.0f)
            lineTo(5.0f, 19.0f)
            close()
            moveTo(13.45f, 10.0f)
            horizontalLineToRelative(-2.9f)
            verticalLineToRelative(3.0f)
            lineTo(8.0f, 13.0f)
            lineToRelative(4.0f, 4.0f)
            lineToRelative(4.0f, -4.0f)
            horizontalLineToRelative(-2.55f)
            close()
        }
    }
}
// === FilledKeyboardArrowUp (Filled.KeyboardArrowUp, autoMirror=false) ===
internal val VecFilledKeyboardArrowUp: ImageVector by lazy {
    buildMaterialVector("Filled.KeyboardArrowUp", false) {
        path(fill = SolidColor(Color.Black), fillAlpha = 1.0f, strokeAlpha = 1.0f, pathFillType = PathFillType.NonZero) {
            moveTo(7.41f, 15.41f)
            lineTo(12.0f, 10.83f)
            lineToRelative(4.59f, 4.58f)
            lineTo(18.0f, 14.0f)
            lineToRelative(-6.0f, -6.0f)
            lineToRelative(-6.0f, 6.0f)
            close()
        }
    }
}
// === FilledKeyboardArrowDown (Filled.KeyboardArrowDown, autoMirror=false) ===
internal val VecFilledKeyboardArrowDown: ImageVector by lazy {
    buildMaterialVector("Filled.KeyboardArrowDown", false) {
        path(fill = SolidColor(Color.Black), fillAlpha = 1.0f, strokeAlpha = 1.0f, pathFillType = PathFillType.NonZero) {
            moveTo(7.41f, 8.59f)
            lineTo(12.0f, 13.17f)
            lineToRelative(4.59f, -4.58f)
            lineTo(18.0f, 10.0f)
            lineToRelative(-6.0f, 6.0f)
            lineToRelative(-6.0f, -6.0f)
            lineToRelative(1.41f, -1.41f)
            close()
        }
    }
}
// === FilledClose (Filled.Close, autoMirror=false) ===
internal val VecFilledClose: ImageVector by lazy {
    buildMaterialVector("Filled.Close", false) {
        path(fill = SolidColor(Color.Black), fillAlpha = 1.0f, strokeAlpha = 1.0f, pathFillType = PathFillType.NonZero) {
            moveTo(19.0f, 6.41f)
            lineTo(17.59f, 5.0f)
            lineTo(12.0f, 10.59f)
            lineTo(6.41f, 5.0f)
            lineTo(5.0f, 6.41f)
            lineTo(10.59f, 12.0f)
            lineTo(5.0f, 17.59f)
            lineTo(6.41f, 19.0f)
            lineTo(12.0f, 13.41f)
            lineTo(17.59f, 19.0f)
            lineTo(19.0f, 17.59f)
            lineTo(13.41f, 12.0f)
            close()
        }
    }
}
// === FilledRefresh (Filled.Refresh, autoMirror=false) ===
internal val VecFilledRefresh: ImageVector by lazy {
    buildMaterialVector("Filled.Refresh", false) {
        path(fill = SolidColor(Color.Black), fillAlpha = 1.0f, strokeAlpha = 1.0f, pathFillType = PathFillType.NonZero) {
            moveTo(17.65f, 6.35f)
            curveTo(16.2f, 4.9f, 14.21f, 4.0f, 12.0f, 4.0f)
            curveToRelative(-4.42f, 0.0f, -7.99f, 3.58f, -7.99f, 8.0f)
            reflectiveCurveToRelative(3.57f, 8.0f, 7.99f, 8.0f)
            curveToRelative(3.73f, 0.0f, 6.84f, -2.55f, 7.73f, -6.0f)
            horizontalLineToRelative(-2.08f)
            curveToRelative(-0.82f, 2.33f, -3.04f, 4.0f, -5.65f, 4.0f)
            curveToRelative(-3.31f, 0.0f, -6.0f, -2.69f, -6.0f, -6.0f)
            reflectiveCurveToRelative(2.69f, -6.0f, 6.0f, -6.0f)
            curveToRelative(1.66f, 0.0f, 3.14f, 0.69f, 4.22f, 1.78f)
            lineTo(13.0f, 11.0f)
            horizontalLineToRelative(7.0f)
            verticalLineTo(4.0f)
            lineToRelative(-2.35f, 2.35f)
            close()
        }
    }
}
// === FilledVideocamOff (Filled.VideocamOff, autoMirror=false) ===
internal val VecFilledVideocamOff: ImageVector by lazy {
    buildMaterialVector("Filled.VideocamOff", false) {
        path(fill = SolidColor(Color.Black), fillAlpha = 1.0f, strokeAlpha = 1.0f, pathFillType = PathFillType.NonZero) {
            moveTo(21.0f, 6.5f)
            lineToRelative(-4.0f, 4.0f)
            verticalLineTo(7.0f)
            curveToRelative(0.0f, -0.55f, -0.45f, -1.0f, -1.0f, -1.0f)
            horizontalLineTo(9.82f)
            lineTo(21.0f, 17.18f)
            verticalLineTo(6.5f)
            close()
            moveTo(3.27f, 2.0f)
            lineTo(2.0f, 3.27f)
            lineTo(4.73f, 6.0f)
            horizontalLineTo(4.0f)
            curveToRelative(-0.55f, 0.0f, -1.0f, 0.45f, -1.0f, 1.0f)
            verticalLineToRelative(10.0f)
            curveToRelative(0.0f, 0.55f, 0.45f, 1.0f, 1.0f, 1.0f)
            horizontalLineToRelative(12.0f)
            curveToRelative(0.21f, 0.0f, 0.39f, -0.08f, 0.54f, -0.18f)
            lineTo(19.73f, 21.0f)
            lineTo(21.0f, 19.73f)
            lineTo(3.27f, 2.0f)
            close()
        }
    }
}
