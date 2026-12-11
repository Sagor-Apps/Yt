package com.example.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        PlaylistFolderEntity::class,
        PlaylistEntity::class,
        PlaylistItemEntity::class,
        SubscriptionEntity::class,
        SubscriptionVideoEntity::class,
        WatchHistoryEntity::class,
        DownloadItemEntity::class,
        CachedStreamMetadataEntity::class,
        SponsorSegmentEntity::class,
        SearchHistoryEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class TubeDatabase : RoomDatabase() {
    abstract fun playlistDao(): PlaylistDao
    abstract fun subscriptionDao(): SubscriptionDao
    abstract fun historyDao(): HistoryDao
    abstract fun downloadDao(): DownloadDao
    abstract fun cacheMetadataDao(): CacheMetadataDao
    abstract fun sponsorBlockDao(): SponsorBlockDao
    abstract fun searchHistoryDao(): SearchHistoryDao

    companion object {
        const val DATABASE_NAME = "tube_database.db"

        /**
         * Explicit forward-migration template for future schema upgrades without data loss.
         */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Reserved for future schema updates.
            }
        }
    }
}
