package com.sosapppro.data

import android.content.Context
import androidx.room.Room
import com.sosapppro.chat.CHAT_MIGRATION
import com.sosapppro.chat.DIRECT_CHAT_MIGRATION
import java.security.MessageDigest
import java.util.UUID

/** Each account owns a database and signing key. Never rebind another account's outbox. */
class AccountWorkspaces(private val context: Context, private val namespace: String = "accounts-v1") {
    private val preferences = context.getSharedPreferences(namespace, Context.MODE_PRIVATE)
    private val databases = mutableMapOf<String, SosDatabase>()
    val legacyId = if (namespace == "accounts-v1") "legacy" else "$namespace-legacy"
    fun database(id: String): SosDatabase = synchronized(databases) {
        databases.getOrPut(id) {
            Room.databaseBuilder(context, SosDatabase::class.java,
                if (id == "legacy") "sosapp.db" else "sos-$id.db")
                .addMigrations(CHAT_MIGRATION, DIRECT_CHAT_MIGRATION, com.sosapppro.relay.NEARBY_MIGRATION).build()
        }
    }
    fun identity(id: String) = DeviceIdentity(if (id == "legacy") "sos-device-identity-v1" else "sos-identity-$id")
    private fun key(uid: String) = "account-" + MessageDigest.getInstance("SHA-256")
        .digest(uid.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
    private fun newId() = UUID.randomUUID().toString()
    suspend fun initialize() {
        if (preferences.getBoolean("initialized", false)) return
        val owner = database(legacyId).dao().user()?.cloudUid
        val edit = preferences.edit().putBoolean("initialized", true)
        if (owner == null) edit.putString("guest", legacyId)
        else edit.putString(key(owner), legacyId).putString("guest", newId())
        check(edit.commit()) { "บันทึกการแยกบัญชีไม่ได้ กรุณาตรวจสอบพื้นที่" }
    }
    fun guest(): String = requireNotNull(preferences.getString("guest", null))
    fun account(uid: String): String? = preferences.getString(key(uid), null)
    /** Persist ownership before binding Room so process death can resume binding safely. */
    suspend fun select(uid: String?, adoptGuest: Boolean): String {
        initialize()
        if (uid == null) return guest()
        account(uid)?.let { return it }
        val guest = guest()
        val id = if (adoptGuest && database(guest).dao().user()?.cloudUid == null) guest else newId()
        val edit = preferences.edit().putString(key(uid), id)
        if (id == guest) edit.putString("guest", newId())
        check(edit.commit()) { "บันทึกบัญชีไม่ได้ กรุณาตรวจสอบพื้นที่" }
        return id
    }
    fun close() = synchronized(databases) { databases.values.forEach { it.close() }; databases.clear() }
}
