package com.macdonald.hushline.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/** Renders Hushline's Prefix mark (64x64 viewBox) in crisp Compose geometry. */
@Composable
fun HushlineMark(modifier: Modifier = Modifier, barColor: Color, dotColor: Color) {
    Canvas(modifier) {
        val sx = size.width / 64f
        val sy = size.height / 64f
        val scale = minOf(sx, sy)
        drawLine(
            color = barColor,
            start = Offset(15f * sx, 15f * sy),
            end = Offset(15f * sx, 49f * sy),
            strokeWidth = 9f * scale,
            cap = StrokeCap.Round,
        )
        val r = 4.6f * scale
        val xs = floatArrayOf(33f, 50f)
        val ys = floatArrayOf(15f, 32f, 49f)
        for (y in ys) {
            for (x in xs) {
                drawCircle(color = dotColor, radius = r, center = Offset(x * sx, y * sy))
            }
        }
    }
}

private inline fun outlineIcon(
    name: String,
    crossinline block: ImageVector.Builder.() -> Unit,
): ImageVector = ImageVector.Builder(
    name = name,
    defaultWidth = 24.dp,
    defaultHeight = 24.dp,
    viewportWidth = 24f,
    viewportHeight = 24f,
).apply(block).build()

private fun ImageVector.Builder.strokePath(pathData: androidx.compose.ui.graphics.vector.PathBuilder.() -> Unit) {
    path(
        fill = null,
        stroke = SolidColor(Color.Black),
        strokeLineWidth = 2f,
        strokeLineCap = StrokeCap.Round,
        strokeLineJoin = StrokeJoin.Round,
        pathBuilder = pathData,
    )
}

val NavStatusIcon: ImageVector by lazy {
    outlineIcon("NavStatus") {
        strokePath {
            moveTo(12f, 3f)
            lineTo(19f, 6f)
            verticalLineTo(11.5f)
            curveTo(19f, 16.4f, 16.1f, 20.1f, 12f, 21.5f)
            curveTo(7.9f, 20.1f, 5f, 16.4f, 5f, 11.5f)
            verticalLineTo(6f)
            close()
        }
        strokePath {
            moveTo(9.5f, 12.2f)
            lineTo(11.2f, 14f)
            lineTo(14.8f, 10.2f)
        }
    }
}

val NavRulesIcon: ImageVector by lazy {
    outlineIcon("NavRules") {
        strokePath {
            moveTo(4f, 6f); lineTo(20f, 6f)
            moveTo(4f, 12f); lineTo(14f, 12f)
            moveTo(4f, 18f); lineTo(18f, 18f)
        }
    }
}

val NavLogIcon: ImageVector by lazy {
    outlineIcon("NavLog") {
        strokePath {
            moveTo(12f, 3f)
            arcTo(9f, 9f, 0f, true, true, 11.99f, 3f)
            close()
        }
        strokePath {
            moveTo(12f, 7.5f)
            verticalLineTo(12f)
            lineTo(15f, 14f)
        }
    }
}

val NavToolsIcon: ImageVector by lazy {
    outlineIcon("NavTools") {
        strokePath {
            moveTo(4f, 7f); lineTo(20f, 7f)
            moveTo(4f, 17f); lineTo(20f, 17f)
        }
        strokePath {
            moveTo(9f, 4.5f); verticalLineTo(9.5f)
            moveTo(15f, 14.5f); verticalLineTo(19.5f)
        }
    }
}

val CheckCircleIcon: ImageVector by lazy {
    outlineIcon("CheckCircle") {
        strokePath {
            moveTo(12f, 3f)
            arcTo(9f, 9f, 0f, true, true, 11.99f, 3f)
            close()
        }
        strokePath {
            moveTo(8.5f, 12.3f)
            lineTo(10.8f, 14.6f)
            lineTo(15.6f, 9.8f)
        }
    }
}

val BlockCircleIcon: ImageVector by lazy {
    outlineIcon("BlockCircle") {
        strokePath {
            moveTo(12f, 3f)
            arcTo(9f, 9f, 0f, true, true, 11.99f, 3f)
            close()
        }
        strokePath {
            moveTo(6.4f, 6.4f)
            lineTo(17.6f, 17.6f)
        }
    }
}

val AlertTriangleIcon: ImageVector by lazy {
    outlineIcon("AlertTriangle") {
        strokePath {
            moveTo(10.3f, 4.2f)
            lineTo(2.4f, 18.1f)
            arcTo(2f, 2f, 0f, false, false, 4.1f, 21f)
            horizontalLineTo(19.9f)
            arcTo(2f, 2f, 0f, false, false, 21.6f, 18.1f)
            lineTo(13.7f, 4.2f)
            arcTo(2f, 2f, 0f, false, false, 10.3f, 4.2f)
            close()
        }
        strokePath {
            moveTo(12f, 9.5f); verticalLineTo(13.5f)
            moveTo(12f, 17f); verticalLineTo(17.1f)
        }
    }
}

val InfoCircleIcon: ImageVector by lazy {
    outlineIcon("InfoCircle") {
        strokePath {
            moveTo(12f, 3f)
            arcTo(9f, 9f, 0f, true, true, 11.99f, 3f)
            close()
        }
        strokePath {
            moveTo(12f, 11f); verticalLineTo(16.5f)
            moveTo(12f, 7.8f); verticalLineTo(7.9f)
        }
    }
}

val PlusIcon: ImageVector by lazy {
    outlineIcon("Plus") {
        strokePath {
            moveTo(12f, 5f); verticalLineTo(19f)
            moveTo(5f, 12f); horizontalLineTo(19f)
        }
    }
}

val ChevronDownIcon: ImageVector by lazy {
    outlineIcon("ChevronDown") {
        strokePath {
            moveTo(6f, 9f)
            lineTo(12f, 15f)
            lineTo(18f, 9f)
        }
    }
}

val ChevronRightIcon: ImageVector by lazy {
    outlineIcon("ChevronRight") {
        strokePath {
            moveTo(9f, 6f)
            lineTo(15f, 12f)
            lineTo(9f, 18f)
        }
    }
}
