package com.sosapppro.ui

import com.sosapppro.ui.icons.PhosphorIcons
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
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

/** Branding only: this screen has no SOS action and never sends a request. */
@Composable internal fun AppStartupScreen(
    ready: Boolean, error: String?, onRetry: () -> Unit, onFinished: () -> Unit,
) {
    val finished by rememberUpdatedState(onFinished)
    val fill = remember { Animatable(.08f) }
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val resumed = lifecycle.isAtLeast(Lifecycle.State.RESUMED)
    val phase = if (resumed && error == null) {
        rememberInfiniteTransition(label = "startup-wave").animateFloat(0f, 1f,
            infiniteRepeatable(tween(2_400, easing = LinearEasing)), label = "startup-phase")
    } else rememberUpdatedState(.3f)
    LaunchedEffect(ready, error, resumed) {
        if (!resumed || error != null) return@LaunchedEffect
        if (ready) {
            fill.animateTo(1f, tween(360, easing = FastOutSlowInEasing))
            finished()
        } else {
            // Decorative loading motion, not a percentage of initialization work.
            fill.snapTo(.08f)
            fill.animateTo(.78f, tween(1_800, easing = FastOutSlowInEasing))
        }
    }
    val sosAccent = SosRed
    val mutedColor = Muted
    val fontScale = LocalDensity.current.fontScale.coerceAtLeast(1f)
    BoxWithConstraints(Modifier.fillMaxSize().background(com.sosapppro.ui.Canvas).safeDrawingPadding()) {
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = maxHeight)
        .padding(horizontal = 28.dp, vertical = 32.dp).testTag("app-startup"),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Text("SOSAppPro", style = MaterialTheme.typography.headlineLarge, color = Ink)
        Spacer(Modifier.height(4.dp))
        Text("อยู่ใกล้กัน ช่วยกันได้", style = MaterialTheme.typography.bodyLarge, color = Muted,
            textAlign = TextAlign.Center)
        Spacer(Modifier.height(32.dp))
        Box(Modifier.size(246.dp).clearAndSetSemantics {}, contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val radius = size.minDimension / 2
                drawCircle(Brush.radialGradient(listOf(sosAccent.copy(alpha = .1f), Color.Transparent),
                    center = center, radius = radius), radius)
                listOf(.82f, .94f).forEach { factor ->
                    drawCircle(sosAccent.copy(alpha = .08f), radius * factor, style = Stroke(1.dp.toPx()))
                }
                if (error == null) drawCircle(sosAccent.copy(alpha = .17f * (1f - phase.value)),
                    radius * (.73f + .26f * phase.value), style = Stroke(1.5.dp.toPx()))
            }
            Box(Modifier.size(176.dp).shadow(12.dp, CircleShape, ambientColor = sosAccent.copy(alpha = .16f),
                spotColor = sosAccent.copy(alpha = .2f)).background(Color.White, CircleShape)
                .padding(7.dp).clip(CircleShape).background(SosIdleBrush)
                .border(1.dp, Color.White.copy(alpha = .4f), CircleShape), contentAlignment = Alignment.Center) {
                Canvas(Modifier.matchParentSize()) { drawSosWater(fill.value, phase.value * 2f * PI.toFloat()) }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(PhosphorIcons.Broadcast, null, Modifier.size(25.dp), tint = Color.White)
                    Text("SOS", color = Color.White, fontWeight = FontWeight.Bold,
                        fontSize = (48f / fontScale).sp, lineHeight = (57f / fontScale).sp)
                }
            }
        }
        Spacer(Modifier.height(24.dp))
        Text(if (error != null) "ยังเปิดแอปไม่ได้" else if (ready) "พร้อมแล้ว" else "กำลังเตรียมแอป…",
            style = MaterialTheme.typography.titleMedium, color = Ink, textAlign = TextAlign.Center,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        Spacer(Modifier.height(6.dp))
        Text(error ?: "พร้อมช่วยเหลือ เมื่อคุณต้องการ", style = MaterialTheme.typography.bodyMedium,
            color = Muted, textAlign = TextAlign.Center)
        if (error != null) {
            Spacer(Modifier.height(20.dp))
            Button(onClick = onRetry, shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = sosAccent),
                modifier = Modifier.heightIn(min = 50.dp).testTag("startup-retry")) { Text("ลองเปิดอีกครั้ง") }
        }
    }
    }
}
