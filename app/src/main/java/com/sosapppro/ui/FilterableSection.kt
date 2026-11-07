package com.sosapppro.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.sosapppro.ui.icons.PhosphorIcons

@Composable internal fun SearchSection(
    tag: String, title: String, badge: String, searchHint: String, search: String, onSearch: (String) -> Unit,
    accent: Color, accentBackground: Color, content: @Composable () -> Unit,
) {
    Surface(Modifier.fillMaxWidth().testTag("$tag-section"), shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surface, shadowElevation = 2.dp) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold, color = Ink)
                Surface(shape = CircleShape, color = accentBackground,
                    modifier = Modifier.testTag("$tag-count").semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }) {
                    Text(badge, Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                        style = MaterialTheme.typography.labelMedium, color = accent)
                }
            }
            OutlinedTextField(search, onSearch, placeholder = { Text(searchHint, style = MaterialTheme.typography.bodyMedium) },
                leadingIcon = { Icon(PhosphorIcons.MagnifyingGlass, null, tint = Muted) },
                trailingIcon = if (search.isNotEmpty()) {{
                    IconButton(onClick = { onSearch("") }, modifier = Modifier.testTag("$tag-clear-search")) {
                        Icon(PhosphorIcons.X, "ล้างคำค้นหา", Modifier.size(20.dp))
                    }
                }} else null,
                colors = OutlinedTextFieldDefaults.colors(
                    unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = .5f),
                    focusedBorderColor = accent, unfocusedContainerColor = Canvas.copy(alpha = .5f)),
                shape = RoundedCornerShape(14.dp), singleLine = true, textStyle = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.fillMaxWidth().testTag("$tag-search"))
            content()
        }
    }
}

@Composable internal fun FilterableSection(
    tag: String, title: String, badge: String, searchHint: String, search: String, onSearch: (String) -> Unit,
    filterLabel: String, filtered: Boolean, onFilter: (Boolean) -> Unit, accent: Color, accentBackground: Color,
    content: @Composable () -> Unit,
) {
    SearchSection(tag, title, badge, searchHint, search, onSearch, accent, accentBackground) {
        BoxWithConstraints(Modifier.fillMaxWidth().selectableGroup()) {
            @Composable fun Filter(restricted: Boolean, modifier: Modifier) {
                val chosen = filtered == restricted
                val tint = if (chosen) accent else Muted
                Surface(onClick = { onFilter(restricted) }, modifier = modifier
                    .testTag(if (restricted) "$tag-active-filter" else "$tag-all-filter")
                    .semantics { selected = chosen; role = Role.RadioButton },
                    shape = RoundedCornerShape(14.dp), color = if (chosen) accentBackground else MaterialTheme.colorScheme.surface,
                    border = if (chosen) null else BorderStroke(1.dp, Line)) {
                    Row(Modifier.heightIn(min = 48.dp).padding(horizontal = 8.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally)) {
                        Icon(if (restricted) PhosphorIcons.Clock else PhosphorIcons.ListBullets, null, Modifier.size(20.dp), tint = tint)
                        Text(if (restricted) filterLabel else "ทั้งหมด", color = tint,
                            style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center)
                    }
                }
            }
            if (maxWidth < 280.dp || LocalDensity.current.fontScale > 1.3f) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Filter(false, Modifier.fillMaxWidth())
                    Filter(true, Modifier.fillMaxWidth())
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Filter(false, Modifier.weight(1f))
                    Filter(true, Modifier.weight(1f))
                }
            }
        }
        content()
    }
}

@Composable internal fun SectionEmptyState(title: String, detail: String, modifier: Modifier,
    illustration: @Composable () -> Unit) {
    Column(modifier.fillMaxWidth().padding(top = 4.dp, bottom = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        illustration()
        Spacer(Modifier.height(10.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
            color = Ink, textAlign = TextAlign.Center)
        Spacer(Modifier.height(5.dp))
        Text(detail, style = MaterialTheme.typography.bodySmall, color = Muted, textAlign = TextAlign.Center)
    }
}
