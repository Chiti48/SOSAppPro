package com.sosapppro.ui

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import com.sosapppro.relay.ConnectionSearch
import com.sosapppro.ui.icons.PhosphorIcons

@Composable internal fun ConnectionSearchButton(search: ConnectionSearch, onClick: () -> Unit, tag: String, filled: Boolean = true) {
    val visual = if (search == ConnectionSearch.STARTING) ConnectionSearch.SEARCHING else search
    val compact = visual == ConnectionSearch.SEARCHING || visual == ConnectionSearch.CONNECTED
    val solid = filled || compact
    val colors = MaterialTheme.colorScheme
    val background by animateColorAsState(if (solid) colors.primary else Color.Transparent, label = "search background")
    val foreground = if (solid) colors.onPrimary else colors.primary

    BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val diameter = 52.dp
        val expandedWidth = maxWidth
        val width by animateDpAsState(if (compact) diameter else expandedWidth, tween(280), label = "search width")
        val buttonWidth = when {
            filled -> Modifier.width(width)
            compact -> Modifier.width(diameter)
            else -> Modifier.wrapContentWidth()
        }
        Box(buttonWidth.heightIn(min = diameter)
            .shadow(if (solid) 4.dp else 0.dp, CircleShape, spotColor = colors.primary)
            .clip(CircleShape).background(background)
            .testTag(tag).clickable(enabled = search == ConnectionSearch.IDLE, role = Role.Button, onClick = onClick)
            .semantics {
                liveRegion = LiveRegionMode.Polite
                if (compact) contentDescription = when (search) {
                    ConnectionSearch.STARTING -> "กำลังเตรียมค้นหาการเชื่อมต่อ"
                    ConnectionSearch.CONNECTED -> "เชื่อมต่อเครื่องใหม่แล้ว"
                    else -> "กำลังค้นหาการเชื่อมต่อ"
                }
            }, contentAlignment = Alignment.Center) {
            AnimatedContent(visual, transitionSpec = {
                val enter = if (targetState == ConnectionSearch.CONNECTED)
                    scaleIn(spring(dampingRatio = Spring.DampingRatioMediumBouncy), initialScale = 0.6f) + fadeIn()
                else fadeIn(tween(140))
                (enter togetherWith fadeOut(tween(90))).using(null)
            }, label = "search indicator", contentAlignment = Alignment.Center) { phase ->
                when (phase) {
                    ConnectionSearch.SEARCHING -> CircularProgressIndicator(
                        Modifier.size(23.dp).clearAndSetSemantics { },
                        color = foreground, strokeWidth = 2.5.dp)
                    ConnectionSearch.CONNECTED -> Icon(PhosphorIcons.Check, null,
                        Modifier.size(28.dp), tint = foreground)
                    else -> Text(when (phase) {
                        ConnectionSearch.NO_NEW_CONNECTION -> "ยังไม่มีเครื่องใหม่เชื่อมต่อ"
                        ConnectionSearch.FAILED -> "ค้นหาไม่สำเร็จ"
                        else -> "ค้นหาการเชื่อมต่อ"
                    }, modifier = Modifier.wrapContentWidth(unbounded = true).widthIn(max = expandedWidth).padding(8.dp),
                        color = foreground, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}
