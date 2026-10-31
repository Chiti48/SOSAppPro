package com.sosapppro.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import kotlin.math.roundToInt

/** Both swipe directions reveal an action that stays open until tapped or closed. */
@Composable internal fun ReceivedSosActions(id: String, enabled: Boolean, canHelp: Boolean,
    onDelete: () -> Unit, onHelp: () -> Unit, content: @Composable (() -> Boolean) -> Unit) {
    val density = LocalDensity.current
    val reveal = with(density) { 104.dp.toPx() }
    val helpReveal = with(density) { 156.dp.toPx() }
    var offset by remember(id) { mutableFloatStateOf(0f) }
    var dragging by remember(id) { mutableStateOf(false) }
    val animatedOffset by animateFloatAsState(offset, label = "sos-card-swipe")
    val help by rememberUpdatedState(onHelp)
    val delete by rememberUpdatedState(onDelete)
    val closeActions: () -> Boolean = {
        val wasOpen = offset != 0f
        offset = 0f
        wasOpen
    }
    LaunchedEffect(enabled, canHelp) { offset = 0f; dragging = false }
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).testTag("sos-swipe-$id")) {
        if (offset > 0f || animatedOffset > 1f) {
            Box(Modifier.matchParentSize()) {
                Surface(onClick = { offset = 0f; delete() }, enabled = enabled,
                    modifier = Modifier.width(104.dp).fillMaxHeight().testTag("sos-delete-$id"), color = RedSoft) {
                    Column(Modifier.width(104.dp).fillMaxHeight().wrapContentHeight(Alignment.CenterVertically),
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(PhosphorIcons.Trash, null, tint = SosRed)
                        Text("ลบเคส", style = MaterialTheme.typography.labelLarge, color = SosRed)
                        Text("จากรายการนี้", style = MaterialTheme.typography.labelSmall, color = SosRed)
                    }
                }
            }
        } else if (offset < 0f || animatedOffset < -1f) {
            Box(Modifier.matchParentSize(), contentAlignment = Alignment.CenterEnd) {
                Surface(onClick = { offset = 0f; help() }, enabled = enabled && canHelp,
                    modifier = Modifier.width(156.dp).fillMaxHeight().testTag("sos-help-$id"), color = GreenSoft) {
                    Column(Modifier.fillMaxHeight().wrapContentHeight(Alignment.CenterVertically).padding(12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(PhosphorIcons.PaperPlaneTilt, null, tint = SafeGreen)
                        Text("กำลังไปช่วยเหลือ", style = MaterialTheme.typography.labelLarge,
                            textAlign = TextAlign.Center, color = SafeGreen)
                    }
                }
            }
        }
        Box(Modifier.offset { IntOffset((if (dragging) offset else animatedOffset).roundToInt(), 0) }
            .semantics {
                if (enabled) customActions = buildList {
                    if (canHelp) add(CustomAccessibilityAction("แสดงปุ่ม กำลังไปช่วยเหลือ") { offset = -helpReveal; true })
                    add(CustomAccessibilityAction("แสดงปุ่มลบเคส") { offset = reveal; true })
                }
            }
            .pointerInput(id, enabled, canHelp, reveal, helpReveal) {
                if (!enabled) return@pointerInput
                detectHorizontalDragGestures(
                    onDragStart = { dragging = true },
                    onDragCancel = { dragging = false; offset = 0f },
                    onDragEnd = {
                        dragging = false
                        offset = when {
                            canHelp && offset <= -helpReveal / 2 -> -helpReveal
                            offset >= reveal / 2 -> reveal
                            else -> 0f
                        }
                    },
                    onHorizontalDrag = { change, amount ->
                        change.consume()
                        offset = (offset + amount).coerceIn(if (canHelp) -helpReveal else 0f, reveal)
                    },
                )
            }) { content(closeActions) }
    }
}
