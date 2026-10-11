package com.sosapppro.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Device-wide display preferences; account data stays in its own workspace. */
class AppPreferences(context: Context) {
    private val store = context.getSharedPreferences("app-settings", Context.MODE_PRIVATE)
    private val activeOnly = MutableStateFlow(store.getBoolean("received-active-only", false))
    val receivedActiveOnly = activeOnly.asStateFlow()
    fun setReceivedActiveOnly(value: Boolean) {
        check(store.edit().putBoolean("received-active-only", value).commit()) { "บันทึกการตั้งค่าไม่ได้ กรุณาตรวจสอบพื้นที่" }
        activeOnly.value = value
    }
}
