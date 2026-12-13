package com.akash.desktopbrowser

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.akash.desktopbrowser.data.BrowserDatabase
import com.akash.desktopbrowser.data.BrowserSettingsDataStore
import com.akash.desktopbrowser.data.SiteZoomEntity
import com.akash.desktopbrowser.model.BrowserConstants
import com.akash.desktopbrowser.model.BrowserSettings
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ZoomPersistenceTest {

    @Test
    fun `nextZoomStep steps accurately within 50 to 300 percent bounds`() {
        assertEquals(67, BrowserConstants.nextZoomStep(50, zoomIn = true))
        assertEquals(110, BrowserConstants.nextZoomStep(100, zoomIn = true))
        assertEquals(300, BrowserConstants.nextZoomStep(300, zoomIn = true))
        assertEquals(90, BrowserConstants.nextZoomStep(100, zoomIn = false))
        assertEquals(50, BrowserConstants.nextZoomStep(50, zoomIn = false))
        assertEquals(150, BrowserConstants.nextZoomStep(130, zoomIn = true))
        assertEquals(125, BrowserConstants.nextZoomStep(130, zoomIn = false))
    }

    @Test
    fun `settings datastore clamps defaultZoomPercent between 50 and 300`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = BrowserSettingsDataStore(context)

        store.updateSettings(BrowserSettings(defaultZoomPercent = 420))
        assertEquals(300, store.settingsFlow.first().defaultZoomPercent)

        store.updateSettings(BrowserSettings(defaultZoomPercent = 20))
        assertEquals(50, store.settingsFlow.first().defaultZoomPercent)

        store.updateSettings(BrowserSettings(defaultZoomPercent = 150))
        assertEquals(150, store.settingsFlow.first().defaultZoomPercent)
    }

    @Test
    fun `per-site zoom preferences persist across database reopen and migration 3 to 4 works`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "zoom_restart_test_${System.nanoTime()}.db"
        val dbFile: File = context.getDatabasePath(dbName)
        dbFile.delete()

        val firstDb = Room.databaseBuilder(context, BrowserDatabase::class.java, dbName)
            .allowMainThreadQueries()
            .build()
        firstDb.browserDao().upsertSiteZoomPref(SiteZoomEntity(host = "github.com", zoomPercent = 175, updatedAt = 1000L))
        firstDb.browserDao().upsertSiteZoomPref(SiteZoomEntity(host = "wikipedia.org", zoomPercent = 75, updatedAt = 2000L))
        firstDb.close()

        // Reopen database cleanly to simulate browser restart
        val reopenedDb = Room.databaseBuilder(context, BrowserDatabase::class.java, dbName)
            .allowMainThreadQueries()
            .build()
        val githubZoom = reopenedDb.browserDao().getSiteZoomPref("github.com")
        val wikiZoom = reopenedDb.browserDao().getSiteZoomPref("wikipedia.org")
        reopenedDb.close()
        dbFile.delete()

        assertNotNull(githubZoom)
        assertNotNull(wikiZoom)
        assertEquals(175, githubZoom!!.zoomPercent)
        assertEquals(75, wikiZoom!!.zoomPercent)

        // Verify MIGRATION_3_4 creates site_zoom_prefs table on a v3 SQLite database
        val migratedDbName = "zoom_mig_test_${System.nanoTime()}.db"
        val openHelper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(migratedDbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(3) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL("CREATE TABLE IF NOT EXISTS `site_controls` (`host` TEXT NOT NULL PRIMARY KEY, `adBlockEnabled` INTEGER NOT NULL, `darkModeOverride` TEXT NOT NULL, `allowInsecureContent` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL)")
                    }
                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
                })
                .build()
        )
        val sqliteDb = openHelper.writableDatabase
        BrowserDatabase.MIGRATION_3_4.migrate(sqliteDb)
        sqliteDb.execSQL("INSERT INTO `site_zoom_prefs` (`host`, `zoomPercent`, `updatedAt`) VALUES ('docs.google.com', 125, 99)")
        sqliteDb.query("SELECT zoomPercent FROM site_zoom_prefs WHERE host = 'docs.google.com'").use { cursor ->
            assertEquals(true, cursor.moveToFirst())
            assertEquals(125, cursor.getInt(0))
        }
        openHelper.close()
        context.getDatabasePath(migratedDbName).delete()
    }
}
