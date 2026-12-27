package com.example.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        BookmarkEntity::class,
        RecentFileEntity::class,
        NetworkProfileEntity::class,
        TrashItemEntity::class,
        TransferJobEntity::class,
        SearchQueryEntity::class,
        SafGrantEntity::class,
        ReadingItemEntity::class
    ],
    version = 3,
    exportSchema = false
)
abstract class OpenFileDatabase : RoomDatabase() {
    abstract fun dao(): OpenFileDao

    companion object {
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `reading_items` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `title` TEXT NOT NULL,
                        `providerType` TEXT NOT NULL,
                        `uriOrPath` TEXT NOT NULL,
                        `mimeType` TEXT NOT NULL,
                        `extension` TEXT NOT NULL,
                        `sizeBytes` INTEGER NOT NULL,
                        `lastPage` INTEGER NOT NULL,
                        `totalPages` INTEGER NOT NULL,
                        `progressPercent` INTEGER NOT NULL,
                        `isCompleted` INTEGER NOT NULL,
                        `lastOpenedAt` INTEGER NOT NULL,
                        `addedAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_reading_items_uriOrPath` ON `reading_items` (`uriOrPath`)"
                )
            }
        }

        @Volatile
        private var INSTANCE: OpenFileDatabase? = null

        @Volatile
        private var boundAppContext: Context? = null

        fun getInstance(context: Context): OpenFileDatabase {
            val appCtx = context.applicationContext
            val existing = INSTANCE
            if (existing != null && boundAppContext === appCtx) {
                return existing
            }
            return synchronized(this) {
                val current = INSTANCE
                if (current != null && boundAppContext === appCtx) {
                    current
                } else {
                    Room.databaseBuilder(
                        appCtx,
                        OpenFileDatabase::class.java,
                        "openfile_metadata.db"
                    )
                        .addMigrations(MIGRATION_2_3)
                        .fallbackToDestructiveMigration(true)
                        .build()
                        .also {
                            INSTANCE = it
                            boundAppContext = appCtx
                        }
                }
            }
        }
    }
}
