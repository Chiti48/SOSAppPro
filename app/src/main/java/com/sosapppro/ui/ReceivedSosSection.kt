package com.sosapppro.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp

@Composable internal fun ReceivedSosSection(
    count: Int, hasRequests: Boolean, search: String, onSearch: (String) -> Unit,
    activeOnly: Boolean, onFilter: (Boolean) -> Unit, content: @Composable () -> Unit,
) {
    FilterableSection(
        tag = "received", title = "SOS ที่ได้รับ", badge = "$count รายการ",
        searchHint = "ค้นหา SOS / ชื่อผู้ส่ง", search = search, onSearch = onSearch,
        filterLabel = "เฉพาะที่เปิดอยู่", filtered = activeOnly, onFilter = onFilter,
        accent = PinkInk, accentBackground = lerp(BrandPink, MaterialTheme.colorScheme.surface, .25f),
    ) {
        if (count == 0) {
            val (title, detail) = when {
                search.isNotBlank() -> "ไม่พบคำขอที่ตรงกับคำค้นหา" to "ลองเปลี่ยนคำค้นหาหรือเลือกดูทั้งหมด"
                hasRequests && activeOnly -> "ยังไม่มีคำขอ SOS ที่เปิดอยู่" to "เลือกทั้งหมดเพื่อดูคำขอที่ผ่านมา"
                else -> "ยังไม่มีคำขอ SOS ใกล้ตัว" to "คำขอที่ได้รับผ่านเครือข่ายจะแสดงที่นี่"
            }
            SectionEmptyState(title, detail, Modifier.testTag("received-empty")) { SosInboxIllustration() }
        } else content()
    }
}

/** Resolution-independent artwork for the empty inbox, using the same palette in both themes. */
@Composable internal fun SosInboxIllustration() {
    val dark = LocalDarkAppearance.current
    val soft = PinkSoft
    val outline = if (dark) Color(0xFF718C9F) else Color(0xFFA4BBC9)
    val paper = if (dark) Color(0xFF354451) else Color(0xFFF8FAFD)
    val fold = if (dark) Color(0xFF263440) else Color(0xFFE7EEF5)
    Canvas(Modifier.size(width = 152.dp, height = 112.dp).clearAndSetSemantics {}) {
        scale(size.width / 200f, size.height / 148f, pivot = Offset.Zero) {
            val backdrop = Path().apply {
                moveTo(14f, 99f)
                cubicTo(0f, 76f, 43f, 27f, 79f, 22f)
                cubicTo(125f, 6f, 129f, 55f, 166f, 64f)
                cubicTo(206f, 72f, 196f, 123f, 168f, 132f)
                cubicTo(120f, 150f, 31f, 131f, 14f, 99f)
                close()
            }
            drawPath(backdrop, soft)
            rotate(-8f, Offset(103f, 82f)) {
                drawRoundRect(Brush.verticalGradient(listOf(paper, fold)), Offset(49f, 47f), Size(106f, 75f), CornerRadius(12f))
                val seams = Path().apply {
                    moveTo(52f, 61f); lineTo(101f, 94f); lineTo(152f, 62f)
                    moveTo(53f, 116f); lineTo(86f, 85f)
                    moveTo(150f, 116f); lineTo(119f, 85f)
                }
                drawPath(seams, outline.copy(alpha = .5f), style = Stroke(3f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                drawRoundRect(outline, Offset(49f, 47f), Size(106f, 75f), CornerRadius(12f), style = Stroke(3.5f))
            }
            val warning = Path().apply {
                moveTo(117f, 76f)
                quadraticTo(122f, 67f, 127f, 76f)
                lineTo(155f, 121f)
                quadraticTo(161f, 132f, 148f, 132f)
                lineTo(97f, 132f)
                quadraticTo(84f, 132f, 90f, 121f)
                close()
            }
            drawPath(warning, Brush.linearGradient(listOf(Color(0xFFF35B7D), SosAction), Offset(92f, 75f), Offset(153f, 130f)))
            drawLine(Color.White, Offset(122f, 91f), Offset(122f, 108f), 5f, StrokeCap.Round)
            drawCircle(Color.White, 2.8f, Offset(122f, 119f))
            listOf(Offset(155f, 28f) to Offset(158f, 16f), Offset(168f, 35f) to Offset(179f, 25f),
                Offset(177f, 48f) to Offset(189f, 46f)).forEach { (start, end) ->
                drawLine(Color(0xFFF5789B), start, end, 4f, StrokeCap.Round)
            }
        }
    }
}
