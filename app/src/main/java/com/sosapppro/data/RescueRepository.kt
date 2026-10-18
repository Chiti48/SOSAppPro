package com.sosapppro.data

import androidx.room.*
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

enum class RescueStage { NEW, ACCEPTED, HELPING, DONE }

// Private work log in the current account's database, never a sender-authored SOS update.
@Entity(tableName = "rescue_cases")
data class RescueCase(
    @PrimaryKey val messageId: String,
    val stage: RescueStage = RescueStage.NEW,
    val note: String = "",
    val updatedAt: Long,
)

@Dao interface RescueDao {
    @Query("SELECT * FROM rescue_cases ORDER BY updatedAt DESC") fun observe(): Flow<List<RescueCase>>
    @Query("SELECT * FROM rescue_cases WHERE messageId = :id") suspend fun getCase(id: String): RescueCase?
    @Upsert suspend fun save(entry: RescueCase)
}

val RESCUE_MIGRATION = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS rescue_cases (messageId TEXT NOT NULL PRIMARY KEY, stage TEXT NOT NULL, note TEXT NOT NULL, updatedAt INTEGER NOT NULL)")
    }
}

class RescueRepository(private val db: SosDatabase, private val now: () -> Long = System::currentTimeMillis) {
    val cases = db.rescueDao().observe()

    suspend fun setStage(id: String, stage: RescueStage) = db.withTransaction {
        val message = requireNotNull(db.dao().message(id)) { "ไม่พบคำขอ SOS" }
        require(!message.mine && !message.deleted) { "ติดตามได้เฉพาะ SOS ที่ได้รับ" }
        val old = db.rescueDao().getCase(id)
        val previous = old?.stage ?: RescueStage.NEW
        if (stage == previous) return@withTransaction
        when (stage) {
            RescueStage.ACCEPTED -> {
                require(previous == RescueStage.NEW) { "สถานะเคสเปลี่ยนแล้ว กรุณาตรวจสอบอีกครั้ง" }
                require(db.dao().user()?.let { it.rescuer && !it.deleted } == true) { "เปิดสถานะพร้อมช่วยเหลือก่อนรับเคส" }
                require(message.active && message.expiresAt > now()) { "คำขอปิดแล้วหรือหมดอายุ กรุณารอข้อมูลล่าสุด" }
            }
            RescueStage.HELPING -> require(previous == RescueStage.ACCEPTED) { "กรุณารับเคสก่อนเริ่มช่วยเหลือ" }
            RescueStage.DONE -> require(previous == RescueStage.ACCEPTED || previous == RescueStage.HELPING) { "ยังไม่ได้รับเคสนี้" }
            RescueStage.NEW -> Unit // Release/reopen only the private work log; keep its notes.
        }
        db.rescueDao().save(RescueCase(id, stage, old?.note.orEmpty(), now()))
    }

    suspend fun saveNote(id: String, note: String) = db.withTransaction {
        require(note.length <= 500) { "บันทึกได้ไม่เกิน 500 ตัวอักษร" }
        val message = requireNotNull(db.dao().message(id)) { "ไม่พบคำขอ SOS" }
        require(!message.mine && !message.deleted) { "บันทึกได้เฉพาะ SOS ที่ได้รับ" }
        val old = db.rescueDao().getCase(id)
        db.rescueDao().save(RescueCase(id, old?.stage ?: RescueStage.NEW, note.trim(), now()))
    }
}
