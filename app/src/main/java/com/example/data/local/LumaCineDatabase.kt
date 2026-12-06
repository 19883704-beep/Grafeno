package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        LinkedFolderEntity::class,
        VideoEntryEntity::class,
        PlaybackStateEntity::class,
        WatchStatEntity::class,
        TitleWatchStatEntity::class,
        HourlyWatchStatEntity::class,
    ],
    version = 4,
    exportSchema = false,
)
abstract class LumaCineDatabase : RoomDatabase() {
    abstract fun lumaCineDao(): LumaCineDao

    companion object {
        @Volatile
        private var INSTANCE: LumaCineDatabase? = null

        val MIGRATION_2_3: Migration = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE video_entries ADD COLUMN detectedCategory TEXT")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS title_watch_stats (
                        dateIso TEXT NOT NULL,
                        videoUri TEXT NOT NULL,
                        categoryKey TEXT NOT NULL,
                        title TEXT NOT NULL,
                        watchedMs INTEGER NOT NULL,
                        weightedSpeedSumMs REAL NOT NULL,
                        PRIMARY KEY(dateIso, videoUri)
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS hourly_watch_stats (
                        dateIso TEXT NOT NULL,
                        hourOfDay INTEGER NOT NULL,
                        watchedMs INTEGER NOT NULL,
                        PRIMARY KEY(dateIso, hourOfDay)
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    "UPDATE watch_stats SET categoryKey = 'SERIES' WHERE categoryKey = 'SERIES_ANIME'",
                )
            }
        }

        val MIGRATION_3_4: Migration = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE video_entries ADD COLUMN synopsis TEXT")
                db.execSQL("ALTER TABLE video_entries ADD COLUMN studioOrAuthor TEXT")
                db.execSQL("ALTER TABLE video_entries ADD COLUMN seasonNumber INTEGER")
                db.execSQL("ALTER TABLE video_entries ADD COLUMN episodeNumber INTEGER")
                db.execSQL("ALTER TABLE video_entries ADD COLUMN releaseYear INTEGER")
                db.execSQL("ALTER TABLE video_entries ADD COLUMN genres TEXT")
                db.execSQL("ALTER TABLE video_entries ADD COLUMN posterRemoteUrl TEXT")
                db.execSQL("ALTER TABLE video_entries ADD COLUMN metadataSource TEXT")
                db.execSQL("ALTER TABLE video_entries ADD COLUMN identificationConfidence REAL NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE video_entries ADD COLUMN isMetadataLocked INTEGER NOT NULL DEFAULT 0")
            }
        }

        fun getInstance(context: Context): LumaCineDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    LumaCineDatabase::class.java,
                    "lumacine_vault.db",
                )
                    .addMigrations(MIGRATION_2_3, MIGRATION_3_4)
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
