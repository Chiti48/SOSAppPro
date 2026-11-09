package com.sosapppro.data

import android.content.Context
import androidx.room.Room
import com.sosapppro.chat.CHAT_MIGRATION
import com.sosapppro.chat.DIRECT_CHAT_MIGRATION
import java.security.MessageDigest
import java.util.UUID
import java.io.File
import java.security.KeyStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Each account owns a database and signing key. Never rebind another account's outbox. */
class AccountWorkspaces(private val context: Context, private val namespace: String = "accounts-v1") {
    private val preferences = context.getSharedPreferences(namespace, Context.MODE_PRIVATE)
    private val databases = mutableMapOf<String, SosDatabase>()
    val legacyId = if (namespace == "accounts-v1") "legacy" else "$namespace-legacy"
    fun database(id: String): SosDatabase = synchronized(databases) {
        databases.getOrPut(id) {
            Room.databaseBuilder(context, SosDatabase::class.java,
                if (id == "legacy") "sosapp.db" else "sos-$id.db")
                .addMigrations(CHAT_MIGRATION, DIRECT_CHAT_MIGRATION, com.sosapppro.relay.NEARBY_MIGRATION, RESCUE_MIGRATION, com.sosapppro.chat.PEER_KEYS_MIGRATION, HIDDEN_SOS_MIGRATION, com.sosapppro.chat.CHAT_RECEIPTS_MIGRATION, com.sosapppro.relay.HOP_TRACE_MIGRATION).build()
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
    /** Called only after Firebase has confirmed account deletion. Resume a partial local wipe on startup. */
    fun markDeleted(uid: String) {
        check(preferences.edit().putString("deleted-account", uid).commit()) { "บันทึกการลบบัญชีในเครื่องไม่ได้" }
    }
    fun deletionPending(): Boolean = preferences.contains("deleted-account")
    suspend fun finishDeletion() = withContext(Dispatchers.IO) {
        val uid = preferences.getString("deleted-account", null) ?: return@withContext
        account(uid)?.let { id ->
            // Keep the empty Room connection valid for observers/workers retiring with the old session.
            database(id).clearAllTables()
            listOf(File(context.filesDir, "chat_uploads/$id"), File(context.cacheDir, "chat_files/$id")).forEach {
                check(!it.exists() || it.deleteRecursively()) { "ลบไฟล์ของบัญชีไม่สำเร็จ กรุณาเปิดแอปอีกครั้ง" }
            }
            val keys = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            keys.deleteEntry(if (id == "legacy") "sos-device-identity-v1" else "sos-identity-$id")
            keys.deleteEntry("sos-mesh-$id")
            listOf("notification-ledger-$id", "live-location-$id").forEach {
                check(context.getSharedPreferences(it, Context.MODE_PRIVATE).edit().clear().commit()) {
                    "ลบการตั้งค่าของบัญชีไม่สำเร็จ กรุณาเปิดแอปอีกครั้ง"
                }
            }
        }
        val push = context.getSharedPreferences("push-registration", Context.MODE_PRIVATE)
        val edit = push.edit().remove("token-$uid")
        push.all.keys.filter { it.startsWith("subscribed-$uid-") }.forEach(edit::remove)
        check(edit.commit()) { "ลบการตั้งค่าแจ้งเตือนของบัญชีไม่สำเร็จ" }
        check(preferences.edit().remove(key(uid)).remove("deleted-account").commit()) { "ลบข้อมูลบัญชีในเครื่องไม่สำเร็จ" }
    }
    fun close() = synchronized(databases) { databases.values.forEach { it.close() }; databases.clear() }
}
