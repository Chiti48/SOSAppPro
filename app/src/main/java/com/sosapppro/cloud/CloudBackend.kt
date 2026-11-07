package com.sosapppro.cloud

import android.app.Activity
import android.content.Context
import androidx.credentials.CredentialManager
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.NoCredentialException
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.AuthCredential
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.MemoryCacheSettings
import com.google.firebase.storage.FirebaseStorage
import com.sosapppro.BuildConfig
import com.sosapppro.data.*
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class CloudNotConfigured : IllegalStateException("รุ่นนี้ยังไม่ได้ตั้งค่า Cloud ใช้งานออฟไลน์ต่อได้")
class AccountRequired : IllegalStateException("กรุณาผูกบัญชี Cloud หรือเข้าสู่ระบบอีกครั้ง")
class RevisionConflict : IllegalStateException("ข้อมูล Cloud มีรุ่นอื่น กรุณาตรวจสอบก่อนส่งซ้ำ")

class CloudBackend(context: Context, appName: String = "sos-cloud") {
    val accountGate = Mutex()
    val transfers = AccountTransfers()
    private val credentials = CredentialManager.create(context)
    suspend fun clearCredentialState() {
        if (mode == "CLOUD") credentials.clearCredentialState(ClearCredentialStateRequest())
    }
    val mode = BuildConfig.CLOUD_MODE
    val configured = mode == "EMULATOR" || (mode == "CLOUD" &&
        BuildConfig.FIREBASE_PROJECT_ID.isNotBlank() && BuildConfig.FIREBASE_API_KEY.isNotBlank() && BuildConfig.FIREBASE_APP_ID.isNotBlank())
    private val app: FirebaseApp? = if (!configured) null else {
        val options = if (mode == "EMULATOR") FirebaseOptions.Builder()
            .setProjectId("demo-sosapppro").setApplicationId("1:123456789:android:abcdef123456")
            .setApiKey("demo-api-key-not-a-production-secret").build()
        else FirebaseOptions.Builder().setProjectId(BuildConfig.FIREBASE_PROJECT_ID)
            .setApplicationId(BuildConfig.FIREBASE_APP_ID).setApiKey(BuildConfig.FIREBASE_API_KEY).build()
        FirebaseApp.getApps(context).firstOrNull { it.name == appName }
            ?: FirebaseApp.initializeApp(context, options, appName)
    }
    val auth: FirebaseAuth? = app?.let { FirebaseAuth.getInstance(it) }?.apply {
        if (mode == "EMULATOR") useEmulator(BuildConfig.EMULATOR_HOST, 9099)
    }
    val firestore: FirebaseFirestore? = app?.let { FirebaseFirestore.getInstance(it) }?.apply {
        firestoreSettings = FirebaseFirestoreSettings.Builder()
            .setLocalCacheSettings(MemoryCacheSettings.newBuilder().build()).build()
        if (mode == "EMULATOR") useEmulator(BuildConfig.EMULATOR_HOST, 8080)
    }
    val storage: FirebaseStorage? = app?.let {
        when {
            mode == "EMULATOR" -> FirebaseStorage.getInstance(it, "gs://demo-sosapppro.appspot.com").apply { useEmulator(BuildConfig.EMULATOR_HOST, 9199) }
            BuildConfig.STORAGE_BUCKET.isNotBlank() -> FirebaseStorage.getInstance(it, "gs://${BuildConfig.STORAGE_BUCKET}")
            else -> null
        }
    }
    suspend fun emailSignIn(email: String, password: String, register: Boolean): String {
        require(mode == "EMULATOR") { "Email/password ใช้สำหรับ Emulator เท่านั้น" }
        require(email.contains('@') && password.length >= 6) { "ระบุอีเมลและรหัสผ่านอย่างน้อย 6 ตัวอักษร" }
        val auth = auth ?: throw CloudNotConfigured()
        return requireNotNull((if (register) auth.createUserWithEmailAndPassword(email, password)
            else auth.signInWithEmailAndPassword(email, password)).await().user).uid
    }
    suspend fun googleToken(activity: Activity): String {
        if (auth == null) throw CloudNotConfigured()
        require(mode == "CLOUD" && BuildConfig.GOOGLE_CLIENT_ID.isNotBlank()) { "ยังไม่ได้ตั้งค่า Google OAuth client ID" }
        val request = GetCredentialRequest.Builder().addCredentialOption(
            GetSignInWithGoogleOption.Builder(BuildConfig.GOOGLE_CLIENT_ID).build()).build()
        val credential = try { CredentialManager.create(activity).getCredential(activity, request).credential }
        catch (_: NoCredentialException) { throw IllegalStateException("ยังไม่มีบัญชี Google ที่ใช้ได้บนอุปกรณ์นี้") }
        catch (_: GetCredentialCancellationException) { throw IllegalStateException("ยกเลิกการลงชื่อเข้าใช้แล้ว ข้อมูลในเครื่องยังอยู่") }
        require(credential is CustomCredential && credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL)
        return GoogleIdTokenCredential.createFrom(credential.data).idToken
    }
    suspend fun googleSignIn(activity: Activity): String = signInGoogleToken(googleToken(activity))
    suspend fun signInGoogleToken(token: String): String {
        val auth = auth ?: throw CloudNotConfigured()
        return requireNotNull(auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await().user).uid
    }
    fun signOut() { auth?.signOut() }

    fun emailDeletionCredential(password: String): AuthCredential {
        require(mode == "EMULATOR") { "บัญชีจริงต้องยืนยันด้วย Google" }
        val email = auth?.currentUser?.email ?: throw AccountRequired()
        require(password.isNotBlank()) { "กรุณาระบุรหัสผ่านเพื่อยืนยันการลบบัญชี" }
        return EmailAuthProvider.getCredential(email, password)
    }

    /** Reauthentication rejects another account without signing it in or creating a user. */
    suspend fun deleteAccount(expectedUid: String, credential: AuthCredential) {
        val user = auth?.currentUser ?: throw AccountRequired()
        check(user.uid == expectedUid) { "บัญชีเปลี่ยนแล้ว กรุณายืนยันการลบอีกครั้ง" }
        user.reauthenticate(credential).await()
        check(auth?.currentUser?.uid == expectedUid) { "บัญชีเปลี่ยนแล้ว กรุณายืนยันการลบอีกครั้ง" }
        user.delete().await()
    }

    suspend fun upload(entry: OutboxEntity, user: UserEntity, message: MessageEntity?) = accountGate.withLock {
        val db = firestore ?: throw CloudNotConfigured()
        val uid = auth?.currentUser?.uid ?: throw AccountRequired()
        if (user.cloudUid != uid) throw AccountRequired()
        val device = db.collection("users").document(uid).collection("devices").document(user.localUuid)
        val document = if (entry.type == "USER") device else device.collection("messages").document(entry.entityId)
        val values: Map<String, Any?> = if (entry.type == "USER") mapOf(
            "localUuid" to user.localUuid, "ownerUid" to uid, "nodeId" to user.nodeId,
            "displayName" to user.displayName, "rescuer" to user.rescuer, "deleted" to user.deleted,
            "revision" to user.revision, "createdAt" to user.createdAt, "updatedAt" to user.updatedAt,
        ) else {
            val msg = requireNotNull(message)
            require(msg.mine && msg.originNodeId == user.nodeId)
            mapOf("id" to msg.id, "localUuid" to user.localUuid, "ownerUid" to uid,
                "nodeId" to msg.originNodeId, "payload" to msg.payload, "revision" to msg.revision,
                "active" to msg.active, "deleted" to msg.deleted,
                "createdAt" to msg.createdAt, "updatedAt" to msg.updatedAt)
        }
        // Firestore transactions require a server round-trip. Local cache success is never a receipt.
        db.runTransaction { tx ->
            val server = tx.get(document)
            val serverRevision = server.getLong("revision") ?: 0
            if (serverRevision > entry.revision) {
                throw RevisionConflict()
            }
            if (serverRevision == entry.revision) {
                if (values.any { (key, value) -> server.get(key) != value }) throw RevisionConflict()
            } else tx.set(document, values + ("serverUpdatedAt" to FieldValue.serverTimestamp()))
            true
        }.await()
    }
}
