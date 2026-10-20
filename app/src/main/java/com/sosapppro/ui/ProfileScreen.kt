package com.sosapppro.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.sosapppro.BuildConfig
import com.sosapppro.data.UserEntity

enum class ProfilePage(val title: String) {
    OVERVIEW("โปรไฟล์ของคุณ"), EDIT("แก้ไขโปรไฟล์"), ACCOUNT("บัญชี Cloud"), DEVICE("ข้อมูลอุปกรณ์")
}

@Composable internal fun ProfileScreen(profile: UserEntity, page: ProfilePage,
    name: String, rescuer: Boolean, changeName: (String) -> Unit, changeRescuer: (Boolean) -> Unit,
    signedIn: Boolean, accountLabel: String, busy: Boolean, hasActiveSos: Boolean, actions: SosActions,
    navigate: (ProfilePage) -> Unit, openSettings: () -> Unit, deleteProfile: () -> Unit, deleteAccount: () -> Unit) {
    val focus = LocalFocusManager.current
    Column(Modifier.widthIn(max = 640.dp).fillMaxWidth().verticalScroll(rememberScrollState())
        .padding(horizontal = 20.dp).padding(top = 20.dp, bottom = 28.dp)
        .testTag("profile-page-${page.name.lowercase()}"), verticalArrangement = Arrangement.spacedBy(20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (page != ProfilePage.OVERVIEW) IconButton(onClick = { navigate(ProfilePage.OVERVIEW) },
                modifier = Modifier.testTag("profile-back")) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, "กลับไปโปรไฟล์")
            }
            Text(page.title, Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall)
            IconButton(onClick = openSettings, modifier = Modifier.testTag("open-settings")) {
                Icon(Icons.Outlined.Settings, "ตั้งค่าแอป")
            }
        }
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth(), color = PinkInk)
        when (page) {
            ProfilePage.OVERVIEW -> {
                RescueId(profile)
                Text("จัดการข้อมูลของคุณ", style = MaterialTheme.typography.titleMedium, color = Ink)
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    ProfileMenu("แก้ไขโปรไฟล์", "ชื่อที่แสดงและสถานะพร้อมช่วยเหลือ", Icons.Outlined.Edit,
                        "profile-edit") { navigate(ProfilePage.EDIT) }
                    ProfileMenu("บัญชี Cloud", if (signedIn) accountLabel.ifBlank { "ลงชื่อเข้าใช้แล้ว" } else "เข้าสู่ระบบและจัดการบัญชี",
                        Icons.Outlined.Cloud, "profile-account") { navigate(ProfilePage.ACCOUNT) }
                    ProfileMenu("ข้อมูลอุปกรณ์", "ดูรหัสอุปกรณ์ของโปรไฟล์นี้", Icons.Outlined.PhonelinkRing,
                        "profile-device") { navigate(ProfilePage.DEVICE) }
                }
            }
            ProfilePage.EDIT -> {
                Text("ชื่อและสถานะนี้จะแสดงให้คนที่ได้รับ SOS ของคุณเห็น", color = Muted, style = MaterialTheme.typography.bodyMedium)
                Panel {
                    OutlinedTextField(name, { changeName(it.take(40)) }, label = { Text("ชื่อที่แสดง") }, singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("profile-name"), shape = RoundedCornerShape(14.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text("พร้อมช่วยเหลือผู้อื่น", style = MaterialTheme.typography.titleMedium)
                            Text("ระบุด้วยตนเอง ไม่ใช่การยืนยันเจ้าหน้าที่", style = MaterialTheme.typography.bodySmall, color = Muted)
                        }
                        Switch(rescuer, changeRescuer, modifier = Modifier.testTag("rescuer-toggle"),
                            colors = SwitchDefaults.colors(checkedTrackColor = SafeGreen))
                    }
                    val dirty = profile.deleted || name != profile.displayName || rescuer != profile.rescuer
                    PrimaryAction(when { profile.deleted -> "สร้างโปรไฟล์อีกครั้ง"; dirty -> "บันทึกโปรไฟล์"; else -> "บันทึกโปรไฟล์แล้ว" }, Icons.Outlined.Check,
                        enabled = !busy && name.isNotBlank() && dirty, modifier = Modifier.testTag("save-profile")) {
                        focus.clearFocus(); actions.saveProfile(name, rescuer)
                    }
                }
                if (!profile.deleted) TextButton(enabled = !busy, onClick = deleteProfile, modifier = Modifier.testTag("delete-profile")) {
                    Icon(Icons.Outlined.DeleteOutline, null, tint = SosRed)
                    Spacer(Modifier.width(8.dp)); Text("ลบโปรไฟล์", color = SosRed)
                }
            }
            ProfilePage.ACCOUNT -> {
                var email by rememberSaveable { mutableStateOf("") }
                var password by remember { mutableStateOf("") }
                Panel {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconTile(Icons.Outlined.Cloud, PinkInk, PinkSoft)
                        Column(Modifier.weight(1f)) {
                            Text(if (signedIn) "เชื่อมต่อบัญชีแล้ว" else "ยังไม่ได้ผูกบัญชี", style = MaterialTheme.typography.titleMedium)
                            if (signedIn) Text(accountLabel.ifBlank { "ลงชื่อเข้าใช้แล้ว" }, style = MaterialTheme.typography.bodySmall, color = Muted)
                        }
                        HelpButton("บัญชีและการซิงก์ข้อมูล", "ใช้งานออฟไลน์ได้ บัญชีใหม่จะรับข้อมูลผู้ใช้ชั่วคราวบนเครื่องนี้ ส่วนบัญชีที่เคยใช้จะเปิดประวัติเดิมของบัญชีนั้น\n\nหากต้องการเปลี่ยนบัญชี ให้ออกจากบัญชีก่อนแล้วเข้าสู่ระบบด้วยบัญชีที่ต้องการ เครือข่ายใกล้ตัวจะหยุดเมื่อออกจากบัญชี")
                    }
                    if (hasActiveSos) Text("กรุณาปิด SOS ที่ยังเปิดอยู่ก่อนเปลี่ยนหรือลบบัญชี", color = SosRed)
                    if (BuildConfig.CLOUD_MODE == "EMULATOR" && !signedIn) {
                        StatusPill("บัญชีทดสอบเท่านั้น", Icons.Outlined.Science, Amber, AmberSoft)
                        OutlinedTextField(email, { email = it }, label = { Text("อีเมลทดสอบ") }, singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("auth-email"))
                        OutlinedTextField(password, { password = it }, label = { Text("รหัสผ่านทดสอบ (6 ตัวขึ้นไป)") }, singleLine = true,
                            visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth().testTag("auth-password"))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(true to "สร้างบัญชี", false to "เข้าสู่ระบบ").forEach { (register, label) ->
                                OutlinedButton(enabled = !busy, onClick = { actions.emailSignIn(email.trim(), password, register); password = "" }) { Text(label) }
                            }
                        }
                    } else if (BuildConfig.CLOUD_MODE == "CLOUD" && !signedIn) {
                        PrimaryAction("ผูกบัญชี Google", Icons.Outlined.AccountCircle, enabled = !busy, onClick = actions.googleSignIn)
                    } else if (BuildConfig.CLOUD_MODE == "OFFLINE") Text("รุ่น Offline • ไม่มีการเชื่อมต่อ Cloud", style = MaterialTheme.typography.bodySmall)
                    if (signedIn) OutlinedButton(onClick = actions.signOut, enabled = !busy && !hasActiveSos,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("ออกจากบัญชี / เปลี่ยนบัญชี") }
                }
                if (signedIn) OutlinedButton(onClick = deleteAccount, enabled = !busy && !hasActiveSos,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = SosRed),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("delete-account")) {
                    Icon(Icons.Outlined.DeleteForever, null)
                    Spacer(Modifier.width(8.dp)); Text("ลบบัญชีถาวร")
                }
            }
            ProfilePage.DEVICE -> {
                var showDeviceId by rememberSaveable { mutableStateOf(false) }
                Panel {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconTile(Icons.Outlined.PhonelinkRing, PinkInk, PinkSoft)
                        Text("รหัสอุปกรณ์", style = MaterialTheme.typography.titleMedium)
                    }
                    Text("โปรไฟล์ SOS และแชตแยกตามบัญชี กลับเข้าบัญชีเดิมแล้วจะเห็นประวัติเดิมบนเครื่องนี้",
                        style = MaterialTheme.typography.bodyMedium, color = Muted)
                    TextButton(onClick = { showDeviceId = !showDeviceId }, modifier = Modifier.testTag("profile-device-id-toggle")) {
                        Text(if (showDeviceId) "ซ่อนรหัสอุปกรณ์" else "ดูรหัสอุปกรณ์")
                    }
                    if (showDeviceId) SelectionContainer { Text(profile.localUuid, style = MaterialTheme.typography.bodySmall) }
                }
            }
        }
    }
}

@Composable private fun ProfileMenu(title: String, subtitle: String, icon: ImageVector, tag: String, onClick: () -> Unit) {
    Card(onClick = onClick, modifier = Modifier.fillMaxWidth().testTag(tag), shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White)) {
        Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            IconTile(icon, PinkInk, PinkSoft)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = Ink)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Muted)
            }
            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, tint = Muted)
        }
    }
}
