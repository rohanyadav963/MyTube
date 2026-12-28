package com.mytube.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mytube.app.ui.theme.YouTubeRed

/**
 * Custom vector badge matching YouTube (rounded red pill + play triangle)
 * and YouTube Music (red circle + concentric vinyl ring + play triangle).
 */
@Composable
fun MyTubeLogo(
    isMusicMode: Boolean,
    modifier: Modifier = Modifier,
    size: Dp = 28.dp
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height

        if (isMusicMode) {
            val radius = minOf(w, h) / 2f
            val center = Offset(w / 2f, h / 2f)
            drawCircle(color = YouTubeRed, radius = radius, center = center)
            drawCircle(
                color = Color.White,
                radius = radius * 0.56f,
                center = center,
                style = Stroke(width = radius * 0.08f)
            )
            val triangle = Path().apply {
                moveTo(center.x - radius * 0.16f, center.y - radius * 0.25f)
                lineTo(center.x + radius * 0.28f, center.y)
                lineTo(center.x - radius * 0.16f, center.y + radius * 0.25f)
                close()
            }
            drawPath(path = triangle, color = Color.White)
        } else {
            val pillHeight = h * 0.72f
            val pillTop = (h - pillHeight) / 2f
            drawRoundRect(
                color = YouTubeRed,
                topLeft = Offset(0f, pillTop),
                size = Size(w, pillHeight),
                cornerRadius = CornerRadius(w * 0.24f, w * 0.24f)
            )
            val triangle = Path().apply {
                moveTo(w * 0.40f, h * 0.34f)
                lineTo(w * 0.68f, h * 0.50f)
                lineTo(w * 0.40f, h * 0.66f)
                close()
            }
            drawPath(path = triangle, color = Color.White)
        }
    }
}
