package com.sosapppro.ui

import android.os.SystemClock
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircleOutline
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material.icons.outlined.WifiTethering
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI

private const val SOS_HOLD_MS = 3_000L

/** A completed hold toggles SOS once. Accessible activation uses an explicit confirmation. */
@Composable internal fun SosHero(active: Boolean, enabled: Boolean = true, onClick: () -> Unit) {
    val toggleSos by rememberUpdatedState(onClick)
    val haptics = LocalHapticFeedback.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val lifecycle by lifecycleOwner.lifecycle.currentStateAsState()
    val resumed = lifecycle.isAtLeast(Lifecycle.State.RESUMED)
    var visible by remember { mutableStateOf(false) }
    var pressed by remember { mutableStateOf(false) }
    var confirmAccessibleAction by remember(active, enabled) { mutableStateOf(false) }
    val progress = remember { mutableFloatStateOf(0f) }
    val canInteract = enabled && resumed
    val scale by animateFloatAsState(if (pressed) .96f else 1f,
        spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium), label = "sos-press")
    val wave = if ((active || pressed) && visible && resumed && enabled) {
        rememberInfiniteTransition(label = "sos-wave").animateFloat(0f, 1f,
            infiniteRepeatable(tween(2_800, easing = LinearEasing)), label = "sos-wave-phase")
    } else rememberUpdatedState(.35f)
    val label = if (active) "ปิด SOS" else "เปิด SOS ด่วน"
    // Central lettering is a graphic mark; surrounding instructions scale normally.
    val fontScale = LocalDensity.current.fontScale.coerceAtLeast(1f)

    Column(Modifier.fillMaxWidth().testTag("sos-hero"), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(if (active) "SOS ของคุณกำลังเปิดอยู่" else "ต้องการความช่วยเหลือ?",
            style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center, color = Ink)
        Spacer(Modifier.height(4.dp))
        Text(if (active) "กดค้าง 3 วินาที เพื่อปิด SOS" else "กดค้าง 3 วินาที เพื่อส่ง SOS ด่วนพร้อมพิกัด",
            style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center, color = Muted)
        Box(Modifier.padding(vertical = 8.dp).size(246.dp)
            .onGloballyPositioned { visible = !it.boundsInWindow().isEmpty }, contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val radius = size.minDimension / 2
                val ringColor = if (active || pressed) SosRed else Muted
                drawCircle(Brush.radialGradient(listOf(ringColor.copy(alpha = if (active || pressed) .12f else .04f), ringColor.copy(alpha = 0f)),
                    center = center, radius = radius), radius)
                listOf(.82f, .94f).forEach { factor ->
                    drawCircle(ringColor.copy(alpha = if (active || pressed) .085f else .04f), radius * factor, style = Stroke(1.dp.toPx()))
                }
                if (active || pressed) {
                    val phase = wave.value
                    drawCircle(SosRed.copy(alpha = .15f * (1f - phase)), radius * (.75f + .24f * phase),
                        style = Stroke(1.5.dp.toPx()))
                    val dot = center + Offset(radius * .57f, -radius * .67f)
                    drawCircle(Coral.copy(alpha = .1f), 7.dp.toPx(), dot)
                    drawCircle(Coral.copy(alpha = .65f), 2.5.dp.toPx(), dot)
                }
                val trackRadius = 94.dp.toPx()
                drawCircle(ringColor.copy(alpha = .09f), trackRadius, style = Stroke(3.dp.toPx()))
                if (progress.floatValue > 0f) drawArc(SosRed, -90f, 360f * progress.floatValue, false,
                    topLeft = center - Offset(trackRadius, trackRadius),
                    size = Size(trackRadius * 2, trackRadius * 2), style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
            }
            Box(Modifier.size(176.dp)
                .graphicsLayer { scaleX = scale; scaleY = scale; alpha = if (enabled) 1f else .5f }
                .shadow(if (pressed) 4.dp else 12.dp, CircleShape,
                    ambientColor = (if (active || pressed) SosRed else Muted).copy(alpha = .22f),
                    spotColor = (if (active || pressed) SosRed else Muted).copy(alpha = .28f))
                .background(Color.White, CircleShape).border(1.dp, Color.White, CircleShape).padding(7.dp)
                .clip(CircleShape)
                .background(SosIdleBrush, CircleShape)
                .border(1.dp, Color.White.copy(alpha = .35f), CircleShape)
                .pointerInput(active, canInteract) {
                    if (canInteract) detectTapGestures(
                        onPress = {
                            pressed = true
                            coroutineScope {
                                val hold = launch {
                                    val start = SystemClock.uptimeMillis()
                                    // Real time: disabling animations must not skip the three-second hold.
                                    while (isActive && lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                                        val elapsed = SystemClock.uptimeMillis() - start
                                        progress.floatValue = (elapsed.toFloat() / SOS_HOLD_MS).coerceIn(0f, 1f)
                                        if (elapsed >= SOS_HOLD_MS) {
                                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                            toggleSos()
                                            break
                                        }
                                        delay(16)
                                    }
                                }
                                try { tryAwaitRelease() }
                                finally { hold.cancel(); pressed = false; progress.floatValue = 0f }
                            }
                        })
                }
                .onKeyEvent { event ->
                    if (canInteract && event.key in listOf(Key.Enter, Key.NumPadEnter, Key.Spacebar)) {
                        if (event.type == KeyEventType.KeyUp) confirmAccessibleAction = true
                        true
                    } else false
                }
                .focusable(enabled = canInteract)
                .testTag("home-sos-button")
                .clearAndSetSemantics {
                    role = Role.Button
                    contentDescription = label
                    stateDescription = when { !enabled -> "กำลังดำเนินการ"; pressed -> "กำลังกดค้าง ปล่อยเพื่อยกเลิก"; active -> "คำขอเปิดอยู่ กดค้าง 3 วินาทีเพื่อปิด"; else -> "ยังไม่ได้เปิด SOS กดค้าง 3 วินาทีเพื่อส่ง" }
                    if (!canInteract) disabled() else onClick(label = label) { confirmAccessibleAction = true; true }
                }, contentAlignment = Alignment.Center) {
                Canvas(Modifier.matchParentSize()) {
                    // The surface rises to the top exactly at three seconds; closing drains it.
                    val fraction = if (active) 1f - progress.floatValue else progress.floatValue
                    drawSosWater(fraction, progress.floatValue * 6f * PI.toFloat())
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Outlined.WifiTethering, null, Modifier.size(25.dp), tint = Color.White.copy(alpha = .95f))
                    Text("SOS", color = Color.White, fontWeight = FontWeight.Bold,
                        fontSize = (48f / fontScale).sp, lineHeight = (57f / fontScale).sp)
                    Text(if (active) "กดค้างเพื่อปิด" else "กดค้างเพื่อเปิด", color = Color.White,
                        fontSize = (11f / fontScale).sp, lineHeight = (18f / fontScale).sp, fontWeight = FontWeight.Medium)
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            Icon(if (active) Icons.Outlined.CheckCircleOutline else Icons.Outlined.TouchApp, null,
                Modifier.size(16.dp), tint = if (pressed) SosRed else Muted)
            Spacer(Modifier.width(6.dp))
            Text(if (pressed) "ปล่อยก่อนครบเพื่อยกเลิก" else if (active) "เปิด SOS อยู่ • แก้รายละเอียดได้ที่แท็บ SOS" else "ส่งข้อความ “ขอความช่วยเหลือด่วน”",
                style = MaterialTheme.typography.bodySmall, color = if (pressed) SosRed else Muted, textAlign = TextAlign.Center)
        }
    }
    if (confirmAccessibleAction && canInteract) AlertDialog(
        onDismissRequest = { confirmAccessibleAction = false },
        title = { Text("$label?") },
        text = { Text(if (active) "ปิดคำขอความช่วยเหลือที่กำลังเปิดอยู่" else "ส่งข้อความ “ขอความช่วยเหลือด่วน” และขอพิกัดปัจจุบันเพื่อแนบในคำขอ") },
        confirmButton = { TextButton(onClick = { confirmAccessibleAction = false; toggleSos() },
            modifier = Modifier.testTag("confirm-quick-sos")) { Text(label) } },
        dismissButton = { TextButton(onClick = { confirmAccessibleAction = false }) { Text("ยกเลิก") } },
    )
}
