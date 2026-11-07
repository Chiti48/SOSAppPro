package com.sosapppro.location

import android.location.Location
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sosapppro.ui.LocalDarkAppearance
import com.sosapppro.ui.icons.PhosphorIcons
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LocationMapLayout(
    title: String, destination: LocationPoint, now: Long, own: LocationPoint?, gpsStatus: String,
    pack: OfflineMapPack?, busy: Boolean, ready: Boolean, coverage: String, mapNotice: String,
    onBack: () -> Unit, onFit: () -> Unit, onFocus: () -> Unit, onZoom: (Double) -> Unit,
    onMyLocation: () -> Unit, onShowArea: () -> Unit, onManage: () -> Unit, onCredit: () -> Unit,
    mapContent: @Composable (Modifier) -> Unit,
) {
    val sheet = rememberBottomSheetScaffoldState()
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    var peek by remember { mutableStateOf(134.dp) }
    val colors = MaterialTheme.colorScheme
    val palette = if (LocalDarkAppearance.current) colors else colors.copy(
        primary = Color(0xFF922045), onPrimary = Color.White, onSurface = Color(0xFF191619),
        onSurfaceVariant = Color(0xFF554D50), secondaryContainer = Color(0xFFFCECF0),
        surfaceContainerLow = Color(0xFFF9F3F4), surfaceContainerHigh = Color(0xFFF7E2E7),
        surfaceVariant = Color(0xFFF0EEF0),
    )
    MaterialTheme(colorScheme = palette) {
        Surface {
            BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding()) {
                val compactHeight = maxHeight < 450.dp
                Column {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = onBack) {
                            Icon(PhosphorIcons.ArrowLeft, null, Modifier.size(20.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("กลับ")
                        }
                        if (compactHeight) Text(title, Modifier.weight(1f), textAlign = TextAlign.Center,
                            maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
                        TextButton(onClick = onFit, enabled = ready) { Text("ดูทั้งสองจุด") }
                    }
                    if (!compactHeight) LocationSummary(title, destination, now)
                    BottomSheetScaffold(
                        scaffoldState = sheet, sheetPeekHeight = peek, sheetDragHandle = null,
                        sheetShape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
                        sheetContainerColor = palette.surface, sheetContentColor = palette.onSurface,
                        sheetShadowElevation = 6.dp,
                        sheetContent = {
                            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                                MapActionPanel(
                                    packName = pack?.name, distance = own?.let { distanceLabel(it, destination) },
                                    compactHeight = compactHeight, busy = busy, ready = ready,
                                    modifier = Modifier.onSizeChanged { peek = with(density) { it.height.toDp() } },
                                    onMyLocation = onMyLocation, onShowArea = onShowArea, onManage = onManage,
                                    onToggle = {
                                        scope.launch {
                                            if (sheet.bottomSheetState.targetValue == SheetValue.Expanded) sheet.bottomSheetState.partialExpand()
                                            else sheet.bottomSheetState.expand()
                                        }
                                    },
                                )
                                HorizontalDivider()
                                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    if (compactHeight) LocationSummary(title, destination, now)
                                    Text("รายละเอียดแผนที่", style = MaterialTheme.typography.titleMedium)
                                    Text(locationStatus(destination, now), style = MaterialTheme.typography.bodySmall)
                                    Text("แดง: SOS • น้ำเงิน: คุณ • เทา: พิกัดเก่าหรือหยุดแชร์", style = MaterialTheme.typography.bodySmall)
                                    Text("เส้นประคือระยะตรง ไม่ใช่เส้นทางถนน", style = MaterialTheme.typography.bodySmall)
                                    Text(pack?.attribution.orEmpty().ifBlank { "แผนที่นำเข้า • ตรวจเครดิตจากผู้จัดทำไฟล์" },
                                        style = MaterialTheme.typography.labelSmall)
                                    TextButton(onClick = onCredit) { Text("เครดิตและสัญญาอนุญาต OSM") }
                                }
                            }
                        },
                    ) { insets ->
                        Box(Modifier.fillMaxSize()) {
                            // Extend the raster behind the rounded corners while centring the camera in the visible map.
                            mapContent(Modifier.fillMaxSize().padding(bottom = (insets.calculateBottomPadding() - 20.dp).coerceAtLeast(0.dp)).testTag("offline-map"))
                            MapOverlay(
                                modifier = Modifier.fillMaxSize().padding(bottom = insets.calculateBottomPadding()),
                                gpsStatus = if (own != null) "GPS พร้อม" else gpsStatus,
                                attribution = pack?.attribution, busy = busy, ready = ready,
                                message = listOf(mapNotice, coverage.takeIf { ready }.orEmpty()).filter { it.isNotBlank() }.joinToString("\n"),
                                onManage = onManage, onZoom = onZoom, onFocus = onFocus,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MapActionPanel(
    packName: String?, distance: String?, compactHeight: Boolean, busy: Boolean, ready: Boolean,
    modifier: Modifier, onMyLocation: () -> Unit, onShowArea: () -> Unit, onManage: () -> Unit, onToggle: () -> Unit,
) {
    val palette = MaterialTheme.colorScheme
    Column(modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = "รายละเอียดแผนที่", onClick = onToggle)
            .padding(horizontal = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(10.dp))
            Box(Modifier.size(42.dp, 4.dp).background(palette.onSurface.copy(alpha = 0.25f), CircleShape))
            Row(Modifier.fillMaxWidth().padding(vertical = if (compactHeight) 6.dp else 14.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Surface(shape = RoundedCornerShape(9.dp), color = palette.surfaceContainerHigh) {
                    Icon(PhosphorIcons.Buildings, null, Modifier.padding(6.dp).size(18.dp), tint = palette.primary)
                }
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(packName ?: if (busy) "กำลังเตรียมแผนที่" else "แผนที่ออฟไลน์",
                        style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (distance != null) Text(distance, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        BoxWithConstraints(Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, bottom = if (compactHeight) 6.dp else 16.dp)) {
            val stackLabels = maxWidth.value / LocalDensity.current.fontScale < 330
            Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                MapAction(if (distance == null) "เปิดตำแหน่งฉัน" else "ตำแหน่งของฉัน", PhosphorIcons.PaperPlaneTilt,
                    Modifier.weight(1.18f), onMyLocation, stackLabels, primary = true)
                MapAction("ดูพื้นที่แผนที่", PhosphorIcons.MapTrifold, Modifier.weight(1f), onShowArea, stackLabels, enabled = ready)
                MapAction("จัดการแผนที่", PhosphorIcons.GearSix, Modifier.weight(1f), onManage, stackLabels, enabled = !busy)
            }
        }
    }
}

@Composable
private fun MapOverlay(
    modifier: Modifier, gpsStatus: String, attribution: String?, message: String, busy: Boolean, ready: Boolean,
    onManage: () -> Unit, onZoom: (Double) -> Unit, onFocus: () -> Unit,
) {
    BoxWithConstraints(modifier.padding(horizontal = 12.dp, vertical = 16.dp)) {
        val shortMap = maxHeight < 230.dp
        Column(Modifier.fillMaxWidth().padding(end = if (shortMap) 0.dp else 56.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                MapBadge("ออฟไลน์", PhosphorIcons.WifiSlash, false)
                MapBadge(gpsStatus, PhosphorIcons.Crosshair, true)
            }
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (message.isNotBlank()) {
                Surface(shape = RoundedCornerShape(10.dp), shadowElevation = 2.dp) {
                    Text(message,
                        Modifier.padding(horizontal = 10.dp, vertical = 5.dp).testTag("map-coverage"), style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        val manageButton = @Composable { MapTool("เลือกแผนที่ออฟไลน์", PhosphorIcons.Stack, !busy, onManage) }
        val focusButton = @Composable { MapTool("กลับไปที่หมุด", PhosphorIcons.Crosshair, ready, onFocus, round = true) }
        if (shortMap) {
            Row(Modifier.align(Alignment.BottomEnd), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                manageButton()
                MapZoom(ready, onZoom, horizontal = true)
                focusButton()
            }
        } else {
            Column(Modifier.align(Alignment.TopEnd), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)) {
                manageButton()
                MapZoom(ready, onZoom)
            }
            Box(Modifier.align(Alignment.BottomEnd)) { focusButton() }
        }
        attribution?.takeIf { it.isNotBlank() }?.let { credit ->
            Surface(Modifier.align(Alignment.BottomStart).padding(end = if (shortMap) 216.dp else 56.dp),
                shape = RoundedCornerShape(4.dp), color = MaterialTheme.colorScheme.surface.copy(alpha = 0.90f)) {
                Text(credit.substringBefore(" • "), Modifier.padding(horizontal = 4.dp), style = MaterialTheme.typography.labelSmall,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun LocationSummary(title: String, point: LocationPoint, now: Long) {
    val colors = MaterialTheme.colorScheme
    Surface(Modifier.fillMaxWidth().padding(start = 6.dp, end = 6.dp, bottom = 8.dp), shape = RoundedCornerShape(16.dp),
        color = colors.surfaceContainerLow, contentColor = colors.onSurface) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Surface(shape = RoundedCornerShape(12.dp), color = colors.surfaceContainerHigh) {
                Icon(PhosphorIcons.MapPinFill, null, Modifier.padding(9.dp).size(23.dp), tint = colors.primary)
            }
            Spacer(Modifier.width(9.dp))
            Box(Modifier.size(1.dp, 52.dp).background(colors.onSurfaceVariant.copy(alpha = 0.32f)))
            Spacer(Modifier.width(12.dp))
            Column {
                Text(title.ifBlank { "ตำแหน่งที่แชร์" }, style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val timestamp = remember(point.capturedAt) { SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()).format(Date(point.capturedAt)) }
                Text("${locationStateLabel(point, now)} • $timestamp", style = MaterialTheme.typography.bodySmall)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Icon(PhosphorIcons.MapPin, "พิกัด SOS", Modifier.size(14.dp), tint = colors.onSurfaceVariant)
                    Text("%.5f, %.5f".format(Locale.US, point.latitude, point.longitude),
                        Modifier.testTag("map-coordinates"), style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@Composable
private fun MapBadge(label: String, icon: ImageVector, accent: Boolean) {
    val colors = MaterialTheme.colorScheme
    Surface(shape = CircleShape, shadowElevation = 2.dp, border = BorderStroke(1.5.dp, colors.surface),
        color = if (accent) colors.surfaceContainerHigh else colors.surfaceVariant,
        contentColor = if (accent) colors.primary else colors.onSurface) {
        Row(Modifier.padding(horizontal = 10.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            Icon(icon, null, Modifier.size(18.dp))
            Text(label, style = MaterialTheme.typography.titleSmall)
        }
    }
}

@Composable
private fun MapTool(label: String, icon: ImageVector, enabled: Boolean, action: () -> Unit, round: Boolean = false) {
    Surface(shape = if (round) CircleShape else RoundedCornerShape(14.dp), shadowElevation = 4.dp) {
        IconButton(onClick = action, modifier = Modifier.size(44.dp), enabled = enabled, colors = IconButtonDefaults.iconButtonColors(contentColor = MaterialTheme.colorScheme.primary)) {
            Icon(icon, label, Modifier.size(24.dp))
        }
    }
}

@Composable
private fun MapZoom(enabled: Boolean, onZoom: (Double) -> Unit, horizontal: Boolean = false) {
    val plus = @Composable { IconButton(onClick = { onZoom(1.0) }, modifier = Modifier.size(38.dp), enabled = enabled) { Icon(PhosphorIcons.Plus, "ซูมเข้า", Modifier.size(20.dp)) } }
    val minus = @Composable { IconButton(onClick = { onZoom(-1.0) }, modifier = Modifier.size(38.dp), enabled = enabled) { Icon(PhosphorIcons.Minus, "ซูมออก", Modifier.size(20.dp)) } }
    Surface(shape = RoundedCornerShape(24.dp), shadowElevation = 4.dp) {
        if (horizontal) Row { plus(); minus() }
        else Column(horizontalAlignment = Alignment.CenterHorizontally) {
            plus()
            HorizontalDivider(Modifier.width(26.dp))
            minus()
        }
    }
}

@Composable
private fun MapAction(label: String, icon: ImageVector, modifier: Modifier, action: () -> Unit, stack: Boolean,
                      primary: Boolean = false, enabled: Boolean = true) {
    val colors = MaterialTheme.colorScheme
    Surface(onClick = action, enabled = enabled, modifier = modifier.fillMaxHeight(), shape = RoundedCornerShape(12.dp),
        color = if (primary) colors.primary else colors.secondaryContainer,
        contentColor = if (primary) colors.onPrimary else colors.primary.copy(alpha = if (enabled) 1f else 0.45f)) {
        val glyph = @Composable { Icon(icon, null, Modifier.size(18.dp)) }
        val caption = @Composable { Text(label, style = MaterialTheme.typography.labelMedium, fontSize = 13.sp,
            lineHeight = 19.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center) }
        val inner = Modifier.defaultMinSize(minHeight = 48.dp).padding(horizontal = 4.dp, vertical = 5.dp)
        if (stack) Column(inner, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) { glyph(); caption() }
        else Row(inner, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally)) {
            glyph(); caption()
        }
    }
}

private fun distanceLabel(own: LocationPoint, destination: LocationPoint): String {
    val result = FloatArray(3)
    Location.distanceBetween(own.latitude, own.longitude, destination.latitude, destination.longitude, result)
    val distance = if (result[0] < 1000) "${result[0].toInt()} ม." else "%.1f กม.".format(result[0] / 1000)
    return "ระยะตรง $distance • ทิศจากเหนือ ${((result[1] + 360) % 360).toInt()}°"
}
