package com.sosapppro.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import com.sosapppro.ui.icons.PhosphorIcons

@Composable internal fun LocationAttachmentIndicator(attached: Boolean, fresh: Boolean, locating: Boolean) {
    val resumed = LocalLifecycleOwner.current.lifecycle.currentStateAsState().value
        .isAtLeast(Lifecycle.State.RESUMED)
    val tint by animateColorAsState(when {
        locating -> PinkInk
        !attached -> Muted
        fresh -> SafeGreen
        else -> Amber
    }, label = "location tint")
    val phase = if (resumed) {
        rememberInfiniteTransition(label = "location motion").animateFloat(
            0f, 1f, infiniteRepeatable(tween(if (locating) 1100 else 2400, easing = LinearEasing)),
            label = "location phase").value
    } else 0f
    val settle by animateFloatAsState(if (attached && !locating) 1f else .88f,
        spring(dampingRatio = Spring.DampingRatioMediumBouncy), label = "location settle")
    val description = when {
        locating -> "กำลังหาพิกัด"
        !attached -> "ยังไม่ได้แนบพิกัด"
        fresh -> "แนบพิกัดล่าสุดแล้ว"
        else -> "พิกัดเก่า กดใช้พิกัดล่าสุดเพื่ออัปเดต"
    }
    Box(Modifier.fillMaxWidth().height(112.dp).testTag("location-attachment")
        .clearAndSetSemantics {
            contentDescription = description
            liveRegion = LiveRegionMode.Polite
        }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(104.dp)) {
            val radius = size.minDimension * .36f
            drawCircle(tint.copy(alpha = .07f), radius)
            if (attached && fresh && !locating) {
                drawCircle(tint.copy(alpha = .35f * (1f - phase)), radius + 14.dp.toPx() * phase,
                    style = Stroke(2.dp.toPx()))
                drawCircle(tint.copy(alpha = .3f), radius, style = Stroke(1.5.dp.toPx()))
            } else {
                drawCircle(tint.copy(alpha = .35f), radius, style = Stroke(1.5.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 5.dp.toPx()),
                        if (locating) phase * 40.dp.toPx() else 0f)))
            }
        }
        Icon(if (attached && !locating) PhosphorIcons.MapPinFill else PhosphorIcons.MapPin,
            null, Modifier.size(42.dp).graphicsLayer {
                scaleX = settle; scaleY = settle
                translationY = if (!attached || locating)
                    (-3.dp.toPx() * kotlin.math.sin(phase * 2 * Math.PI)).toFloat() else 0f
            }, tint = tint)
        Box(Modifier.offset(x = 23.dp, y = 22.dp).size(26.dp)
            .background(MaterialTheme.colorScheme.surface, CircleShape), contentAlignment = Alignment.Center) {
            Icon(when {
                locating -> PhosphorIcons.Crosshair
                !attached -> PhosphorIcons.Minus
                fresh -> PhosphorIcons.CheckCircle
                else -> PhosphorIcons.Clock
            }, null, Modifier.size(22.dp).graphicsLayer { rotationZ = if (locating) phase * 360f else 0f }, tint = tint)
        }
    }
}
