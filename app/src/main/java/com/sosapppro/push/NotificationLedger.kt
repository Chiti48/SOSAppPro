package com.sosapppro.push

import android.content.Context

/** Shared by Firestore and FCM callbacks, including after process recreation. */
class NotificationLedger(context: Context, session: String) {
    private val preferences = context.getSharedPreferences("notification-ledger-$session", Context.MODE_PRIVATE)

    fun once(id: String, show: () -> Boolean) = synchronized(lock) {
        if (preferences.contains(id)) return@synchronized
        if (show()) {
            val edit = preferences.edit().putLong(id, System.currentTimeMillis())
            // Bound local storage without clearing dedup state every time the app starts.
            preferences.all.entries.sortedByDescending { it.value as? Long ?: 0L }.drop(1999)
                .forEach { edit.remove(it.key) }
            edit.commit()
        }
    }

    companion object { private val lock = Any() }
}
