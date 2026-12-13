package com.akash.desktopbrowser.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "bookmark_folders")
data class BookmarkFolderEntity(
    @PrimaryKey val id: String,
    val name: String,
    val createdAt: Long
)

@Entity(tableName = "bookmarks")
data class BookmarkEntity(
    @PrimaryKey val id: String,
    val title: String,
    val url: String,
    val folderId: String,
    val createdAt: Long
)

@Entity(tableName = "history")
data class HistoryEntity(
    @PrimaryKey val id: String,
    val title: String,
    val url: String,
    val visitedAt: Long
)

@Entity(tableName = "downloads")
data class DownloadEntity(
    @PrimaryKey val id: String,
    val downloadManagerId: Long,
    val fileName: String,
    val url: String,
    val mimeType: String,
    val timestamp: Long
)

@Entity(tableName = "shortcuts")
data class ShortcutEntity(
    @PrimaryKey val id: String,
    val title: String,
    val url: String,
    val iconType: String,
    val sortOrder: Int
)

@Entity(tableName = "tab_sessions")
data class TabSessionEntity(
    @PrimaryKey val id: String,
    val url: String,
    val title: String,
    val isDesktopMode: Boolean,
    val zoomPercent: Int,
    val sortOrder: Int,
    val isActive: Boolean
)

@Entity(tableName = "site_controls")
data class SiteControlEntity(
    @PrimaryKey val host: String,
    val adBlockEnabled: Boolean = true,
    val darkModeOverride: String = "AUTO", // AUTO, DARK, LIGHT
    val allowInsecureContent: Boolean = false,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "site_permissions", primaryKeys = ["host", "permission"])
data class SitePermissionEntity(
    val host: String,
    val permission: String, // CAMERA, MICROPHONE, LOCATION, NOTIFICATIONS
    val granted: Boolean,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "userscripts")
data class UserscriptEntity(
    @PrimaryKey val id: String,
    val name: String,
    val namespace: String = "",
    val version: String = "1.0",
    val description: String = "",
    val source: String,
    val enabled: Boolean = true,
    val matches: String, // newline separated @match / @include patterns
    val excludes: String = "", // newline separated @exclude patterns
    val runAt: String = "document-end", // document-start, document-end, document-idle
    val grants: String = "", // newline separated @grant permissions
    val requires: String = "", // newline separated @require URLs
    val connects: String = "", // newline separated @connect domains
    val updateUrl: String = "",
    val installedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "installed_addons")
data class InstalledAddonEntity(
    @PrimaryKey val id: String,
    val slug: String,
    val name: String,
    val summary: String,
    val version: String,
    val permissionsText: String,
    val homepageUrl: String,
    val enabled: Boolean = true,
    val installedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "filter_lists")
data class FilterListEntity(
    @PrimaryKey val id: String,
    val name: String,
    val url: String,
    val enabled: Boolean = true,
    val ruleCount: Int = 0,
    val lastUpdatedMs: Long = 0L
)

@Entity(tableName = "site_zoom_prefs")
data class SiteZoomEntity(
    @PrimaryKey val host: String,
    val zoomPercent: Int = 100,
    val updatedAt: Long = System.currentTimeMillis()
)

@Dao
interface BrowserDao {
    @Query("SELECT * FROM bookmark_folders ORDER BY createdAt ASC")
    fun observeFolders(): Flow<List<BookmarkFolderEntity>>

    @Query("SELECT COUNT(*) FROM bookmark_folders")
    suspend fun folderCount(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFolder(folder: BookmarkFolderEntity)

    @Query("DELETE FROM bookmark_folders WHERE id = :folderId")
    suspend fun deleteFolder(folderId: String)

    @Query("SELECT * FROM bookmarks ORDER BY createdAt DESC")
    fun observeBookmarks(): Flow<List<BookmarkEntity>>

    @Query("SELECT COUNT(*) FROM bookmarks")
    suspend fun bookmarkCount(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBookmark(item: BookmarkEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBookmarks(items: List<BookmarkEntity>)

    @Query("DELETE FROM bookmarks WHERE id = :id")
    suspend fun deleteBookmarkById(id: String)

    @Query("DELETE FROM bookmarks WHERE LOWER(url) = LOWER(:url)")
    suspend fun deleteBookmarkByUrl(url: String)

    @Query("UPDATE bookmarks SET folderId = :targetFolderId WHERE folderId = :oldFolderId")
    suspend fun moveBookmarksToFolder(oldFolderId: String, targetFolderId: String)

    @Query("SELECT * FROM history ORDER BY visitedAt DESC LIMIT 500")
    fun observeHistory(): Flow<List<HistoryEntity>>

    @Query("SELECT * FROM history ORDER BY visitedAt DESC LIMIT 1")
    suspend fun latestHistoryItem(): HistoryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHistory(item: HistoryEntity)

    @Query("DELETE FROM history WHERE id = :id")
    suspend fun deleteHistoryById(id: String)

    @Query("DELETE FROM history WHERE visitedAt >= :sinceTimestamp")
    suspend fun deleteHistorySince(sinceTimestamp: Long)

    @Query("DELETE FROM history")
    suspend fun clearAllHistory()

    @Query("SELECT * FROM downloads ORDER BY timestamp DESC")
    fun observeDownloads(): Flow<List<DownloadEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDownload(item: DownloadEntity)

    @Query("DELETE FROM downloads WHERE id = :id")
    suspend fun deleteDownloadById(id: String)

    @Query("DELETE FROM downloads")
    suspend fun clearAllDownloads()

    @Query("SELECT * FROM shortcuts ORDER BY sortOrder ASC")
    fun observeShortcuts(): Flow<List<ShortcutEntity>>

    @Query("SELECT COUNT(*) FROM shortcuts")
    suspend fun shortcutCount(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertShortcut(item: ShortcutEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertShortcuts(items: List<ShortcutEntity>)

    @Query("DELETE FROM shortcuts WHERE id = :id")
    suspend fun deleteShortcutById(id: String)

    @Query("SELECT * FROM tab_sessions ORDER BY sortOrder ASC")
    suspend fun getSavedTabs(): List<TabSessionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSavedTabs(tabs: List<TabSessionEntity>)

    @Query("DELETE FROM tab_sessions")
    suspend fun clearSavedTabs()

    // --- Per-site Controls (Ad block allowlist + Dark/Light site override) ---
    @Query("SELECT * FROM site_controls")
    fun observeSiteControls(): Flow<List<SiteControlEntity>>

    @Query("SELECT * FROM site_controls")
    suspend fun getAllSiteControls(): List<SiteControlEntity>

    @Query("SELECT * FROM site_controls WHERE host = :host LIMIT 1")
    suspend fun getSiteControl(host: String): SiteControlEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSiteControl(control: SiteControlEntity)

    @Query("DELETE FROM site_controls WHERE host = :host")
    suspend fun deleteSiteControl(host: String)

    // --- Per-site Runtime Permissions (Camera, Microphone, Location, Notifications) ---
    @Query("SELECT * FROM site_permissions ORDER BY updatedAt DESC")
    fun observeSitePermissions(): Flow<List<SitePermissionEntity>>

    @Query("SELECT * FROM site_permissions WHERE host = :host AND permission = :permission LIMIT 1")
    suspend fun getSitePermission(host: String, permission: String): SitePermissionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSitePermission(item: SitePermissionEntity)

    @Query("DELETE FROM site_permissions WHERE host = :host AND permission = :permission")
    suspend fun deleteSitePermission(host: String, permission: String)

    @Query("DELETE FROM site_permissions WHERE updatedAt >= :sinceTimestamp")
    suspend fun deleteSitePermissionsSince(sinceTimestamp: Long)

    @Query("DELETE FROM site_permissions")
    suspend fun clearAllSitePermissions()

    @Query("DELETE FROM downloads WHERE timestamp >= :sinceTimestamp")
    suspend fun deleteDownloadsSince(sinceTimestamp: Long)

    // --- Userscripts ---
    @Query("SELECT * FROM userscripts ORDER BY installedAt DESC")
    fun observeUserscripts(): Flow<List<UserscriptEntity>>

    @Query("SELECT * FROM userscripts")
    suspend fun getAllUserscripts(): List<UserscriptEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertUserscript(script: UserscriptEntity)

    @Query("DELETE FROM userscripts WHERE id = :id")
    suspend fun deleteUserscript(id: String)

    // --- Installed Add-ons (GeckoView / AMO metadata) ---
    @Query("SELECT * FROM installed_addons ORDER BY installedAt DESC")
    fun observeInstalledAddons(): Flow<List<InstalledAddonEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertInstalledAddon(addon: InstalledAddonEntity)

    @Query("DELETE FROM installed_addons WHERE id = :id")
    suspend fun deleteInstalledAddon(id: String)

    // --- Ad Blocker Filter Lists ---
    @Query("SELECT * FROM filter_lists ORDER BY name ASC")
    fun observeFilterLists(): Flow<List<FilterListEntity>>

    @Query("SELECT * FROM filter_lists")
    suspend fun getAllFilterLists(): List<FilterListEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFilterList(list: FilterListEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFilterLists(lists: List<FilterListEntity>)

    @Query("DELETE FROM filter_lists WHERE id = :id")
    suspend fun deleteFilterList(id: String)

    // --- Per-Site Zoom Preferences (50%..300%) ---
    @Query("SELECT * FROM site_zoom_prefs ORDER BY updatedAt DESC")
    fun observeSiteZoomPrefs(): Flow<List<SiteZoomEntity>>

    @Query("SELECT * FROM site_zoom_prefs WHERE host = :host LIMIT 1")
    suspend fun getSiteZoomPref(host: String): SiteZoomEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSiteZoomPref(pref: SiteZoomEntity)

    @Query("DELETE FROM site_zoom_prefs WHERE host = :host")
    suspend fun deleteSiteZoomPref(host: String)

    @Query("DELETE FROM site_zoom_prefs")
    suspend fun clearAllSiteZoomPrefs()
}

@Database(
    entities = [
        BookmarkFolderEntity::class,
        BookmarkEntity::class,
        HistoryEntity::class,
        DownloadEntity::class,
        ShortcutEntity::class,
        TabSessionEntity::class,
        SiteControlEntity::class,
        SitePermissionEntity::class,
        UserscriptEntity::class,
        InstalledAddonEntity::class,
        FilterListEntity::class,
        SiteZoomEntity::class
    ],
    version = 4,
    exportSchema = false
)
abstract class BrowserDatabase : RoomDatabase() {
    abstract fun browserDao(): BrowserDao

    companion object {
        @Volatile
        private var INSTANCE: BrowserDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `site_controls` (
                        `host` TEXT NOT NULL,
                        `adBlockEnabled` INTEGER NOT NULL DEFAULT 1,
                        `darkModeOverride` TEXT NOT NULL DEFAULT 'AUTO',
                        `updatedAt` INTEGER NOT NULL DEFAULT 0,
                        PRIMARY KEY(`host`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `userscripts` (
                        `id` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `namespace` TEXT NOT NULL DEFAULT '',
                        `version` TEXT NOT NULL DEFAULT '1.0',
                        `description` TEXT NOT NULL DEFAULT '',
                        `source` TEXT NOT NULL,
                        `enabled` INTEGER NOT NULL DEFAULT 1,
                        `matches` TEXT NOT NULL,
                        `excludes` TEXT NOT NULL DEFAULT '',
                        `runAt` TEXT NOT NULL DEFAULT 'document-end',
                        `grants` TEXT NOT NULL DEFAULT '',
                        `requires` TEXT NOT NULL DEFAULT '',
                        `updateUrl` TEXT NOT NULL DEFAULT '',
                        `installedAt` INTEGER NOT NULL DEFAULT 0,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `installed_addons` (
                        `id` TEXT NOT NULL,
                        `slug` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `summary` TEXT NOT NULL,
                        `version` TEXT NOT NULL,
                        `permissionsText` TEXT NOT NULL,
                        `homepageUrl` TEXT NOT NULL,
                        `enabled` INTEGER NOT NULL DEFAULT 1,
                        `installedAt` INTEGER NOT NULL DEFAULT 0,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `filter_lists` (
                        `id` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `url` TEXT NOT NULL,
                        `enabled` INTEGER NOT NULL DEFAULT 1,
                        `ruleCount` INTEGER NOT NULL DEFAULT 0,
                        `lastUpdatedMs` INTEGER NOT NULL DEFAULT 0,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE `site_controls` ADD COLUMN `allowInsecureContent` INTEGER NOT NULL DEFAULT 0"
                )
                db.execSQL(
                    "ALTER TABLE `userscripts` ADD COLUMN `connects` TEXT NOT NULL DEFAULT ''"
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `site_permissions` (
                        `host` TEXT NOT NULL,
                        `permission` TEXT NOT NULL,
                        `granted` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL DEFAULT 0,
                        PRIMARY KEY(`host`, `permission`)
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `site_zoom_prefs` (
                        `host` TEXT NOT NULL,
                        `zoomPercent` INTEGER NOT NULL DEFAULT 100,
                        `updatedAt` INTEGER NOT NULL DEFAULT 0,
                        PRIMARY KEY(`host`)
                    )
                    """.trimIndent()
                )
            }
        }

        fun getInstance(context: Context): BrowserDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    BrowserDatabase::class.java,
                    "akash_desktop_browser.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
