package com.sosapppro.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ThemeMode { SYSTEM, LIGHT, DARK }

/** Device-wide display preferences; account data stays in its own workspace. */
class AppPreferences(context: Context) {
    private val store = context.getSharedPreferences("app-settings", Context.MODE_PRIVATE)
    private val activeOnly = MutableStateFlow(store.getBoolean("received-active-only", false))
    val receivedActiveOnly = activeOnly.asStateFlow()
    private val theme = MutableStateFlow(runCatching {
        ThemeMode.valueOf(store.getString("theme-mode", ThemeMode.SYSTEM.name)!!)
    }.getOrDefault(ThemeMode.SYSTEM))
    val themeMode = theme.asStateFlow()
    fun setThemeMode(value: ThemeMode) {
        check(store.edit().putString("theme-mode", value.name).commit()) { "บันทึกการตั้งค่าไม่ได้ กรุณาตรวจสอบพื้นที่" }
        theme.value = value
    }
    fun setReceivedActiveOnly(value: Boolean) {
        check(store.edit().putBoolean("received-active-only", value).commit()) { "บันทึกการตั้งค่าไม่ได้ กรุณาตรวจสอบพื้นที่" }
        activeOnly.value = value
    }
}
