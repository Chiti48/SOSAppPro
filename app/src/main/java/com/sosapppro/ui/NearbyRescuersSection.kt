package com.sosapppro.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import com.sosapppro.relay.NearbyNode

@Composable internal fun NearbyRescuersSection(
    rescuers: List<NearbyNode>, now: Long, search: String, onSearch: (String) -> Unit,
    freshOnly: Boolean, onFilter: (Boolean) -> Unit, onChat: (String) -> Unit,
) {
    val query = search.trim()
    val matches = rescuers.filter { it.name.ifBlank { "ผู้ช่วยเหลือใกล้ตัว" }.contains(query, ignoreCase = true) }
    val fresh = matches.filter { it.expiresAt > now }
    val visible = if (freshOnly) fresh else matches
    val green = if (LocalDarkAppearance.current) Color(0xFF244132) else Color(0xFFDEF2D9)
    FilterableSection(
        tag = "rescuer", title = "ผู้ช่วยเหลือใกล้ตัว", badge = "${fresh.size} สถานะล่าสุด",
        searchHint = "ค้นหาผู้ช่วยเหลือ", search = search, onSearch = onSearch,
        filterLabel = "สถานะล่าสุด", filtered = freshOnly, onFilter = onFilter,
        accent = SafeGreen, accentBackground = green,
    ) {
        if (visible.isEmpty()) {
            val (title, detail) = when {
                rescuers.isEmpty() -> "ยังไม่มีผู้ช่วยเหลือใกล้ตัว" to "รายการผู้ช่วยเหลือของคุณจะแสดงที่นี่"
                matches.isEmpty() -> "ไม่พบผู้ช่วยเหลือที่ตรงกับคำค้นหา" to "ลองเปลี่ยนชื่อที่ค้นหาหรือล้างคำค้นหา"
                else -> "ยังไม่มีผู้ช่วยเหลือที่มีสถานะล่าสุด" to "เลือกทั้งหมดเพื่อดูผู้ช่วยเหลือที่เคยประกาศสถานะ"
            }
            SectionEmptyState(title, detail, Modifier.testTag("rescuer-empty")) { RescuersIllustration() }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                visible.forEach { node ->
                    key(node.nodeId) { NearbyRescuerCard(node, now) { onChat(node.nodeId) } }
                }
            }
        }
    }
}

@Composable private fun RescuersIllustration() {
    val dark = LocalDarkAppearance.current
    val backdrop = if (dark) Color(0xFF24362D) else Color(0xFFEEF7E9)
    val silhouette = if (dark) Color(0xFF597368) else Color(0xFFC9D8D6)
    val leaf = Color(0xFF92C65D)
    val forest = Color(0xFF599944)
    Canvas(Modifier.size(172.dp, 112.dp).clearAndSetSemantics {}) {
        scale(size.width / 210f, size.height / 138f, pivot = Offset.Zero) {
            val wash = Path().apply {
                moveTo(6f, 87f)
                cubicTo(9f, 58f, 46f, 36f, 74f, 41f)
                cubicTo(108f, 49f, 123f, 36f, 153f, 36f)
                cubicTo(183f, 36f, 208f, 60f, 205f, 88f)
                cubicTo(201f, 120f, 168f, 124f, 108f, 125f)
                cubicTo(53f, 125f, 3f, 124f, 6f, 87f)
                close()
            }
            drawPath(wash, backdrop)
            val shoulders = Path().apply {
                moveTo(-27f, 119f)
                cubicTo(-27f, 98f, -15f, 86f, 0f, 86f)
                cubicTo(15f, 86f, 27f, 98f, 27f, 119f)
                quadraticTo(0f, 126f, -27f, 119f)
                close()
            }
            for (x in listOf(55f, 155f)) {
                drawCircle(silhouette, 15f, Offset(x, 70f))
                translate(left = x) { drawPath(shoulders, silhouette) }
            }
            val body = Path().apply {
                moveTo(66f, 124f)
                cubicTo(66f, 97f, 81f, 78f, 105f, 78f)
                cubicTo(129f, 78f, 144f, 97f, 144f, 124f)
                quadraticTo(144f, 128f, 139f, 129f)
                quadraticTo(105f, 135f, 71f, 129f)
                quadraticTo(66f, 128f, 66f, 124f)
                close()
            }
            val uniform = Brush.linearGradient(listOf(leaf, forest), Offset(77f, 63f), Offset(131f, 128f))
            drawPath(body, uniform)
            drawCircle(leaf, 20f, Offset(105f, 54f))
            val shield = Path().apply {
                moveTo(105f, 89f)
                quadraticTo(111f, 93f, 119f, 93f)
                lineTo(119f, 104f)
                quadraticTo(119f, 115f, 105f, 121f)
                quadraticTo(91f, 115f, 91f, 104f)
                lineTo(91f, 93f)
                quadraticTo(99f, 93f, 105f, 89f)
                close()
            }
            drawPath(shield, Color.White)
            drawLine(forest, Offset(99f, 104f), Offset(111f, 104f), 4f, StrokeCap.Round)
            drawLine(forest, Offset(105f, 98f), Offset(105f, 110f), 4f, StrokeCap.Round)
            drawLine(leaf, Offset(105f, 19f), Offset(105f, 7f), 4f, StrokeCap.Round)
            drawLine(leaf, Offset(88f, 23f), Offset(81f, 15f), 4f, StrokeCap.Round)
            drawLine(leaf, Offset(122f, 23f), Offset(129f, 15f), 4f, StrokeCap.Round)
        }
    }
}
