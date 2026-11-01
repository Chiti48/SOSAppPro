package com.sosapppro.ui

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.sosapppro.ui.icons.PhosphorIcons
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/** Both swipe directions reveal an action that stays open until tapped or closed. */
@Composable internal fun ReceivedSosActions(id: String, enabled: Boolean, canHelp: Boolean,
    border: BorderStroke,
    onDelete: () -> Unit, onHelp: () -> Unit, content: @Composable (() -> Boolean) -> Unit) {
    val density = LocalDensity.current
    val reveal = with(density) { 104.dp.toPx() }
    val helpReveal = with(density) { 156.dp.toPx() }
    var offset by remember(id) { mutableFloatStateOf(0f) }
    var confirmingDelete by remember(id) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    var settling by remember(id) { mutableStateOf<Job?>(null) }
    val settleTo: (Float) -> Unit = { target ->
        settling?.cancel()
        settling = scope.launch {
            animate(offset, target, animationSpec = spring(dampingRatio = 1f, stiffness = 600f)) { value, _ -> offset = value }
        }
    }
    val help by rememberUpdatedState(onHelp)
    val delete by rememberUpdatedState(onDelete)
    val closeActions: () -> Boolean = {
        val wasOpen = abs(offset) > .5f
        settleTo(0f)
        wasOpen
    }
    LaunchedEffect(enabled, canHelp) { settling?.cancel(); offset = 0f }
    val shape = RoundedCornerShape(24.dp)
    val helpInk = if (LocalDarkAppearance.current) Color(0xFF123321) else Color.White
    // A single outline clips both actions and the square moving face, so the join never has a rounded gap.
    Box(Modifier.fillMaxWidth().clip(shape).border(border, shape).testTag("sos-swipe-$id")) {
        if (offset > .5f) {
            Box(Modifier.matchParentSize().background(SosRed)) {
                Surface(onClick = { settleTo(0f); confirmingDelete = true }, enabled = enabled,
                    modifier = Modifier.width(104.dp).fillMaxHeight().testTag("sos-delete-$id"),
                    color = SosRed, contentColor = MaterialTheme.colorScheme.onError) {
                    Column(Modifier.fillMaxSize().padding(10.dp), verticalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterVertically),
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(PhosphorIcons.Trash, null, Modifier.size(26.dp))
                        Text("ลบเคส", style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
                        Text("จากรายการนี้", style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center)
                    }
                }
            }
        } else if (offset < -.5f) {
            Box(Modifier.matchParentSize().background(SafeGreen), contentAlignment = Alignment.CenterEnd) {
                Surface(onClick = { settleTo(0f); help() }, enabled = enabled && canHelp,
                    modifier = Modifier.width(156.dp).fillMaxHeight().testTag("sos-help-$id"), color = SafeGreen, contentColor = helpInk) {
                    Column(Modifier.fillMaxSize().padding(12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically)) {
                        Icon(PhosphorIcons.PaperPlaneTilt, null, Modifier.size(26.dp))
                        Text("ส่งข้อความ", style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
                        Text("กำลังไปช่วยเหลือ", style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
                    }
                }
            }
        }
        Box(Modifier.offset { IntOffset(offset.roundToInt(), 0) }
            .semantics {
                if (enabled) customActions = buildList {
                    if (canHelp) add(CustomAccessibilityAction("แสดงปุ่มส่งข้อความ กำลังไปช่วยเหลือ") { settleTo(-helpReveal); true })
                    add(CustomAccessibilityAction("แสดงปุ่มลบเคส") { settleTo(reveal); true })
                }
            }
            .pointerInput(id, enabled, canHelp, reveal, helpReveal) {
                if (!enabled) return@pointerInput
                detectHorizontalDragGestures(
                    onDragStart = { settling?.cancel() },
                    onDragCancel = { settleTo(0f) },
                    onDragEnd = {
                        settleTo(when {
                            canHelp && offset <= -helpReveal / 2 -> -helpReveal
                            offset >= reveal / 2 -> reveal
                            else -> 0f
                        })
                    },
                    onHorizontalDrag = { change, amount ->
                        change.consume()
                        offset = (offset + amount).coerceIn(if (canHelp) -helpReveal else 0f, reveal)
                    },
                )
            }) { content(closeActions) }
    }
    if (confirmingDelete) {
        AlertDialog(onDismissRequest = { confirmingDelete = false },
            icon = { Icon(PhosphorIcons.Trash, null, tint = SosRed) },
            title = { Text("ลบการ์ดนี้ออกจากรายการ?") },
            text = { Text("การ์ดนี้จะถูกลบออกจากรายการของคุณ โดยไม่ปิดคำขอ SOS ของผู้ส่ง และไม่ลบประวัติแชต") },
            confirmButton = {
                TextButton(enabled = enabled, onClick = { confirmingDelete = false; delete() },
                    colors = ButtonDefaults.textButtonColors(contentColor = SosRed),
                    modifier = Modifier.testTag("sos-confirm-delete-$id")) { Text("ลบ") }
            },
            dismissButton = {
                TextButton(onClick = { confirmingDelete = false },
                    modifier = Modifier.testTag("sos-cancel-delete-$id")) { Text("ยกเลิก") }
            })
    }
}
