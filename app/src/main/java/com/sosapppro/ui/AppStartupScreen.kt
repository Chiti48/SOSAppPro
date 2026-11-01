package com.sosapppro.ui

import com.sosapppro.ui.icons.PhosphorIcons
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Branding only: this screen has no SOS action and never sends a request. */
@Composable internal fun AppStartupScreen(
    ready: Boolean, error: String?, onRetry: () -> Unit, onFinished: () -> Unit,
) {
    val finished by rememberUpdatedState(onFinished)
    val fill = remember { Animatable(.08f) }
    val entrance = remember { Animatable(0f) }
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val resumed = lifecycle.isAtLeast(Lifecycle.State.RESUMED)
    val phase = if (resumed && error == null) {
        rememberInfiniteTransition(label = "startup-signal").animateFloat(0f, 1f,
            infiniteRepeatable(tween(3_600, easing = LinearEasing)), label = "startup-orbit")
    } else rememberUpdatedState(.25f)
    LaunchedEffect(resumed) {
        if (resumed) entrance.animateTo(1f, tween(420, easing = FastOutSlowInEasing))
    }
    LaunchedEffect(ready, error, resumed) {
        if (!resumed || error != null) return@LaunchedEffect
        if (ready) {
            fill.animateTo(1f, tween(650, easing = FastOutSlowInEasing))
            finished()
        } else {
            // Decorative loading motion, not a percentage of initialization work.
            fill.snapTo(.08f)
            fill.animateTo(.78f, tween(1_800, easing = FastOutSlowInEasing))
        }
    }
    val accent = SosRed
    val signal = if (LocalDarkAppearance.current) Color(0xFF6CDAD5) else Color(0xFF168B91)
    val background = com.sosapppro.ui.Canvas
    val grid = Line
    val fontScale = LocalDensity.current.fontScale.coerceAtLeast(1f)
    BoxWithConstraints(Modifier.fillMaxSize().background(background).testTag("app-startup")) {
        Canvas(Modifier.matchParentSize().clearAndSetSemantics {}) {
            val glowCenter = Offset(size.width * .12f, size.height * .3f)
            drawCircle(Brush.radialGradient(listOf(accent.copy(alpha = .09f), Color.Transparent),
                center = glowCenter, radius = size.width * .9f), size.width * .9f, glowCenter)
            val signalCenter = Offset(size.width, size.height * .65f)
            drawCircle(Brush.radialGradient(listOf(signal.copy(alpha = .08f), Color.Transparent),
                center = signalCenter, radius = size.width * .8f), size.width * .8f, signalCenter)
            val step = 32.dp.toPx()
            for (x in 0..(size.width / step).toInt()) {
                for (y in 0..(size.height / step).toInt()) {
                    drawCircle(grid.copy(alpha = .65f), 1.dp.toPx(), Offset(x * step, y * step))
                }
            }
        }
        val heroSize = minOf(280.dp, maxWidth - 48.dp)
        Column(Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState())
            .heightIn(min = maxHeight - 64.dp).padding(horizontal = 24.dp, vertical = 32.dp)
            .graphicsLayer { alpha = entrance.value; translationY = (1f - entrance.value) * 18.dp.toPx() },
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surface.copy(alpha = .8f),
                border = BorderStroke(1.dp, Line)) {
                Row(Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    Icon(PhosphorIcons.Broadcast, null, Modifier.size(16.dp), tint = signal)
                    Text("ทุกสัญญาณมีความหมาย", style = MaterialTheme.typography.labelMedium, color = Muted)
                }
            }
            Spacer(Modifier.height(28.dp))
            Box(Modifier.size(heroSize).clearAndSetSemantics {}, contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize()) {
                    val radius = size.minDimension / 2
                    val angle = phase.value * 360f
                    drawCircle(Brush.radialGradient(listOf(accent.copy(alpha = .17f), Color.Transparent),
                        center = center, radius = radius), radius)
                    listOf(.72f, .87f, .99f).forEach { factor ->
                        drawCircle(accent.copy(alpha = .1f), radius * factor, style = Stroke(1.dp.toPx()))
                    }
                    repeat(48) { index ->
                        val radians = index * PI.toFloat() / 24f
                        val inner = radius * if (index % 4 == 0) .94f else .96f
                        drawLine(signal.copy(alpha = if (index % 4 == 0) .4f else .17f),
                            center + Offset(cos(radians), sin(radians)) * inner,
                            center + Offset(cos(radians), sin(radians)) * (radius * .99f), 1.dp.toPx())
                    }
                    listOf(.87f to angle, .72f to -angle - 70f).forEachIndexed { index, (factor, start) ->
                        val orbitRadius = radius * factor
                        val tint = if (index == 0) accent else signal
                        drawArc(tint.copy(alpha = .8f), startAngle = start, sweepAngle = 65f, useCenter = false,
                            topLeft = center - Offset(orbitRadius, orbitRadius), size = Size(orbitRadius * 2, orbitRadius * 2),
                            style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
                        val radians = (start + 65f) * PI.toFloat() / 180f
                        val point = center + Offset(cos(radians), sin(radians)) * orbitRadius
                        drawCircle(tint.copy(alpha = .12f), 9.dp.toPx(), point)
                        drawCircle(tint, 3.dp.toPx(), point)
                    }
                    if (error == null) drawCircle(signal.copy(alpha = .2f * (1f - phase.value)),
                        radius * (.65f + .34f * phase.value), style = Stroke(1.5.dp.toPx()))
                }
                Box(Modifier.size(heroSize * .57f)
                    .graphicsLayer {
                        val breath = 1f + .025f * sin(phase.value * 2f * PI.toFloat())
                        scaleX = breath; scaleY = breath
                    }
                    .shadow(22.dp, CircleShape, ambientColor = accent.copy(alpha = .25f), spotColor = accent.copy(alpha = .3f))
                    .background(MaterialTheme.colorScheme.surface, CircleShape).padding(6.dp).clip(CircleShape)
                    .background(Brush.linearGradient(listOf(Color(0xFFFF6275), SosAction, Color(0xFFA8103B))))
                    .border(1.dp, Color.White.copy(alpha = .45f), CircleShape), contentAlignment = Alignment.Center) {
                    Canvas(Modifier.matchParentSize()) { drawSosWater(fill.value, phase.value * 2f * PI.toFloat()) }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(PhosphorIcons.Broadcast, null, Modifier.size(26.dp), tint = Color.White)
                        Text("SOS", color = Color.White, fontWeight = FontWeight.Bold,
                            fontSize = (44f / fontScale).sp, lineHeight = (54f / fontScale).sp)
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
            Text("SOSAppPro", style = MaterialTheme.typography.headlineLarge, color = Ink)
            Text("อยู่ใกล้กัน ช่วยกันได้", style = MaterialTheme.typography.bodyLarge, color = Muted,
                textAlign = TextAlign.Center)
            Spacer(Modifier.height(32.dp))
            Column(Modifier.widthIn(max = 300.dp).fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface.copy(alpha = .8f), RoundedCornerShape(22.dp))
                .border(1.dp, Line, RoundedCornerShape(22.dp)).padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(if (error != null) "ยังเปิดแอปไม่ได้" else if (ready) "พร้อมแล้ว" else "กำลังเตรียมแอป…",
                    style = MaterialTheme.typography.titleMedium, color = Ink, textAlign = TextAlign.Center,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                Text(error ?: "พร้อมช่วยเหลือ เมื่อคุณต้องการ", style = MaterialTheme.typography.bodySmall,
                    color = Muted, textAlign = TextAlign.Center)
                if (error == null) {
                    Canvas(Modifier.padding(top = 8.dp).fillMaxWidth().height(4.dp).clip(CircleShape)
                        .semantics { progressBarRangeInfo = ProgressBarRangeInfo.Indeterminate }) {
                        drawRect(accent.copy(alpha = .1f))
                        if (ready) drawRect(Brush.horizontalGradient(listOf(accent, signal)))
                        else {
                            val x = (phase.value * 1.5f - .5f) * size.width
                            drawRect(Brush.horizontalGradient(listOf(Color.Transparent, accent, signal, Color.Transparent),
                                startX = x, endX = x + size.width * .5f), topLeft = Offset(x, 0f),
                                size = Size(size.width * .5f, size.height))
                        }
                    }
                } else {
                    Button(onClick = onRetry, shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = MaterialTheme.colorScheme.onError),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).testTag("startup-retry")) { Text("ลองเปิดอีกครั้ง") }
                }
            }
        }
    }
}
