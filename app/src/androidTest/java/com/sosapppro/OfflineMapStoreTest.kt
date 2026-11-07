package com.sosapppro

import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import com.sosapppro.location.*
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.File

class OfflineMapStoreTest {
    private val context get() = ApplicationProvider.getApplicationContext<SOSApplication>()

    @Test fun bundledTilesCoverBothProvincesAtEveryZoomAndStyleIsEntirelyLocal() {
        val pack = OfflineMapStore(context).installBundled()
        val locations = listOf(14.03556 to 100.72635, 13.75 to 100.5, 13.50 to 100.42, 13.23 to 100.45,
            13.85 to 100.90, 14.02 to 100.53, 14.25 to 100.75, 14.15 to 100.95, 14.05 to 100.35)
        for (z in pack.minZoom..pack.maxZoom) for ((lat, lon) in locations)
            assertTrue("missing $lat,$lon at zoom $z", pack.hasTile(lat, lon, z.toDouble()))
        assertFalse(pack.hasTile(14.5, 100.5, 16.0))
        assertTrue(pack.hasTile(14.03556, 100.72635, 20.0)) // Overzoom reads the highest saved level.
        val style = OfflineMapRenderer.styleJson(pack)
        assertTrue(org.json.JSONObject(style).getJSONObject("sources").getJSONObject("offline").getJSONArray("tiles").getString(0).startsWith("mbtiles://"))
        assertFalse(style.contains("https:")); assertFalse(style.contains("http:"))
    }

    @Test fun upgradeReplacesOldBundledSelectionButPreservesImportedSelection() {
        val store = OfflineMapStore(context)
        val prefs = context.getSharedPreferences("offline-maps", android.content.Context.MODE_PRIVATE)
        val original = store.selected()
        val old = File(context.filesDir, "offline-maps/rmutt-v1.mbtiles")
        try {
            old.writeText("obsolete bundled map")
            prefs.edit().putString("selected", old.name).commit()
            assertEquals(OfflineMapStore.BUNDLED_FILE_NAME, store.selected().file.name)
            assertFalse(old.exists())
            val imported = original.file.inputStream().use { store.import(it) }
            try {
                store.select(imported)
                old.writeText("obsolete bundled map")
                assertEquals(imported.file, store.selected().file)
                assertFalse(old.exists())
            } finally { store.select(original); store.delete(imported) }
        } finally { store.select(original); old.delete() }
    }

    @Test fun importSurvivesReopeningAndBadFilesPreservePreviousMap() {
        val store = OfflineMapStore(context)
        val initial = store.selected()
        val imported = initial.file.inputStream().use { store.import(it) }
        try {
            store.select(imported)
            assertEquals(imported.file, OfflineMapStore(context).selected().file)
            assertTrue(imported.hasTile(14.03556, 100.72635, 16.0))
            val count = store.packs().size
            assertTrue(runCatching { store.import(ByteArrayInputStream("broken file".toByteArray())) }.isFailure)
            assertEquals(count, store.packs().size)
            assertEquals(imported.file, store.selected().file)
            assertTrue(File(context.filesDir, "offline-maps").listFiles()!!.none { it.extension == "tmp" })
        } finally { store.select(initial); store.delete(imported) }
    }

    @Test fun unsupportedVectorAndInvalidBoundsAreRejected() {
        val store = OfflineMapStore(context)
        val initial = store.selected()
        val file = File.createTempFile("map-invalid-", ".mbtiles", context.cacheDir)
        try {
            initial.file.copyTo(file, overwrite = true)
            SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READWRITE).use {
                it.execSQL("UPDATE metadata SET value='pbf' WHERE name='format'")
            }
            val error = file.inputStream().use { runCatching { store.import(it) }.exceptionOrNull() }
            assertEquals("กรุณาเลือกไฟล์ .mbtiles ที่เก็บแผนที่เป็นภาพ PNG, JPEG หรือ WebP", error?.message)
            SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READWRITE).use {
                it.execSQL("UPDATE metadata SET value='png' WHERE name='format'")
                it.execSQL("UPDATE metadata SET value='NaN,14,100,15' WHERE name='bounds'")
            }
            assertTrue(file.inputStream().use { runCatching { store.import(it) }.isFailure })
            assertEquals(initial.file, store.selected().file)
        } finally { file.delete() }
    }
}
