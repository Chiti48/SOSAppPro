package com.sosapppro

import android.app.Application
import android.content.Context
import androidx.room.Room
import com.sosapppro.cloud.*
import com.sosapppro.data.*
import com.sosapppro.relay.NearbyRelay
import com.sosapppro.chat.*
import kotlinx.coroutines.*

class SOSApplication : Application() {
    val graph: AppGraph by lazy { AppGraph(this) }
}
class AppGraph(context: Context) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val database = Room.databaseBuilder(context, SosDatabase::class.java, "sosapp.db").addMigrations(CHAT_MIGRATION).build()
    val repository = SosRepository(database, DeviceIdentity())
    val cloud = CloudBackend(context)
    val scheduler = SyncScheduler(context)
    val relay = NearbyRelay(context, repository, scope)
    val chat = ChatService(context, database, cloud, scope)
}
