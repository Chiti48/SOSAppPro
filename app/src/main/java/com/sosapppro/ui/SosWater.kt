package com.sosapppro.ui

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.sin

internal val SosIdleBrush = Brush.linearGradient(listOf(Color(0xFFADB8C1), Color(0xFF71818E), Color(0xFF526471)))

/** Shared water surface for the SOS control and the non-interactive startup mark. */
internal fun DrawScope.drawSosWater(fraction: Float, phase: Float) {
    val fill = fraction.coerceIn(0f, 1f)
    if (fill <= 0f) return
    val level = size.height * (1f - fill)
    val amplitude = 4.dp.toPx() * sin(PI * fill).toFloat()
    val water = Path().apply {
        moveTo(0f, size.height)
        for (step in 0..60) {
            val x = size.width * step / 60f
            lineTo(x, level + sin(step / 60f * 2f * PI.toFloat() + phase) * amplitude)
        }
        lineTo(size.width, size.height)
        close()
    }
    drawPath(water, Brush.linearGradient(listOf(Color(0xFFFF6378), Color(0xFFEF3354), SosAction)))
}
