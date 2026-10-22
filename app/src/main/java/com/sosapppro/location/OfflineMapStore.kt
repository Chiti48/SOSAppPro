package com.sosapppro.location

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.core.text.HtmlCompat
import java.io.File
import java.io.InputStream
import java.util.UUID
import kotlin.math.*

data class OfflineMapPack(val file: File, val name: String, val bounds: List<Double>,
    val minZoom: Int, val maxZoom: Int, val attribution: String) {
    fun contains(latitude: Double, longitude: Double) = longitude in bounds[0]..bounds[2] && latitude in bounds[1]..bounds[3]

    fun hasTile(latitude: Double, longitude: Double, zoom: Double): Boolean {
        if (!contains(latitude, longitude)) return false
        val z = floor(zoom).toInt().coerceIn(minZoom, maxZoom)
        val n = 1 shl z
        val x = floor((longitude + 180) / 360 * n).toInt().coerceIn(0, n - 1)
        val lat = Math.toRadians(latitude.coerceIn(-85.051128, 85.051128))
        val y = floor((1 - ln(tan(lat) + 1 / cos(lat)) / Math.PI) / 2 * n).toInt().coerceIn(0, n - 1)
        return SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY).use { db ->
            db.rawQuery("SELECT 1 FROM tiles WHERE zoom_level=? AND tile_column=? AND tile_row=? LIMIT 1",
                arrayOf(z.toString(), x.toString(), (n - 1 - y).toString())).use { it.moveToFirst() }
        }
    }
}

/** Files stay in filesDir, never in the evictable cache. Import commits only after validation. */
class OfflineMapStore(private val context: Context) {
    private val directory = File(context.filesDir, "offline-maps").apply { mkdirs() }
    private val preferences = context.getSharedPreferences("offline-maps", Context.MODE_PRIVATE)

    fun installBundled(): OfflineMapPack {
        val file = File(directory, BUNDLED_FILE_NAME)
        if (!file.exists()) context.assets.open("offline-map/bangkok-pathum.mbtiles").use { input ->
            val pending = File.createTempFile("bundled-", ".tmp", directory)
            try {
                pending.outputStream().use { input.copyTo(it) }
                inspect(pending)
                check(pending.renameTo(file)) { "ติดตั้งแผนที่เริ่มต้นไม่สำเร็จ" }
            } finally { pending.delete() }
        }
        return inspect(file, fullValidation = false)
    }

    fun packs(): List<OfflineMapPack> = directory.listFiles().orEmpty().filter { it.extension == "mbtiles" }
        .filter { it.name != "rmutt-v1.mbtiles" }
        .mapNotNull { runCatching { inspect(it, fullValidation = false) }.getOrNull() }.sortedBy { it.name }

    fun selected(): OfflineMapPack {
        val bundled = installBundled()
        val name = preferences.getString("selected", null)
        if (name == "rmutt-v1.mbtiles") select(bundled)
        // Remove only the obsolete bundled file after the new package has been installed and checked.
        File(directory, "rmutt-v1.mbtiles").delete()
        return packs().firstOrNull { it.file.name == name } ?: bundled
    }

    fun select(pack: OfflineMapPack) { preferences.edit().putString("selected", pack.file.name).apply() }

    fun import(uri: Uri): OfflineMapPack = context.contentResolver.openInputStream(uri)?.use { import(it) }
        ?: error("เปิดไฟล์ไม่ได้")

    internal fun import(input: InputStream): OfflineMapPack {
        val pending = File.createTempFile("import-", ".tmp", directory)
        try {
            pending.outputStream().use { output ->
                val buffer = ByteArray(64 * 1024); var total = 0L
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    total += count
                    require(total <= 512L * 1024 * 1024) { "ไฟล์ต้องมีขนาดไม่เกิน 512 MB" }
                    output.write(buffer, 0, count)
                }
            }
            val checked = inspect(pending)
            val target = File(directory, "${UUID.randomUUID()}.mbtiles")
            check(pending.renameTo(target)) { "บันทึกแผนที่ไม่สำเร็จ" }
            return checked.copy(file = target)
        } finally { pending.delete() }
    }

    fun delete(pack: OfflineMapPack) {
        require(pack.file.name != BUNDLED_FILE_NAME)
        check(pack.file.delete()) { "ลบแผนที่ไม่สำเร็จ" }
    }

    companion object {
        const val BUNDLED_FILE_NAME = "bangkok-pathum-v2.mbtiles"
        fun inspect(file: File, fullValidation: Boolean = true): OfflineMapPack = SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY).use { db ->
            // Full scans run once on installation/import, not each time a large regional map is opened.
            if (fullValidation) db.rawQuery("PRAGMA quick_check", null).use { require(it.moveToFirst() && it.getString(0) == "ok") { "ไฟล์แผนที่เสียหาย" } }
            val metadata = mutableMapOf<String, String>()
            db.rawQuery("SELECT name, value FROM metadata", null).use { c -> while (c.moveToNext()) metadata[c.getString(0)] = c.getString(1) }
            require(metadata["format"] in setOf("png", "jpg", "jpeg", "webp")) { "รองรับ MBTiles แบบภาพ PNG/JPEG/WebP เท่านั้น ยังไม่รองรับ Vector/PBF" }
            require(metadata["scheme"] == null || metadata["scheme"] == "tms") { "ไฟล์ต้องใช้พิกัด tile แบบ TMS" }
            val bounds = metadata["bounds"]?.split(',')?.map { it.trim().toDouble() } ?: error("ไฟล์ไม่มีขอบเขตพื้นที่ (bounds)")
            require(bounds.size == 4 && bounds.all { it.isFinite() } && bounds[0] >= -180 && bounds[2] <= 180 &&
                bounds[1] >= -85.051129 && bounds[3] <= 85.051129 && bounds[0] < bounds[2] && bounds[1] < bounds[3]) { "ขอบเขตพื้นที่ไม่ถูกต้อง" }
            var min = 0; var max = 0
            db.rawQuery("SELECT MIN(zoom_level), MAX(zoom_level), COUNT(*) FROM tiles", null).use {
                require(it.moveToFirst() && it.getLong(2) > 0) { "ไฟล์ไม่มีภาพแผนที่" }; min = it.getInt(0); max = it.getInt(1)
            }
            require(min in 0..22 && max in min..22) { "ระดับซูมไม่รองรับ" }
            db.rawQuery("SELECT 1 FROM tiles WHERE zoom_level < 0 OR zoom_level > 22 OR tile_column < 0 OR tile_row < 0 OR tile_column >= (1 << zoom_level) OR tile_row >= (1 << zoom_level) LIMIT 1", null).use {
                require(!it.moveToFirst()) { "พิกัด tile ไม่ถูกต้อง" }
            }
            db.rawQuery("SELECT tile_data FROM tiles LIMIT 1", null).use {
                it.moveToFirst(); val bytes = it.getBlob(0)
                val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
                require(options.outWidth in setOf(256, 512) && options.outWidth == options.outHeight) { "ภาพ tile ต้องเป็น 256 หรือ 512 พิกเซล" }
            }
            val attribution = HtmlCompat.fromHtml(metadata["attribution"].orEmpty(), HtmlCompat.FROM_HTML_MODE_LEGACY).toString().take(2000)
            OfflineMapPack(file, metadata["name"].orEmpty().ifBlank { "แผนที่นำเข้า" }.take(120), bounds, min, max, attribution)
        }
    }
}
