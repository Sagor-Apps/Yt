package com.example.di

import android.content.Context
import androidx.room.Room
import androidx.work.WorkManager
import com.example.data.local.CacheMetadataDao
import com.example.data.local.DownloadDao
import com.example.data.local.HistoryDao
import com.example.data.local.PlaylistDao
import com.example.data.local.SearchHistoryDao
import com.example.data.local.SponsorBlockDao
import com.example.data.local.SubscriptionDao
import com.example.data.local.TubeDatabase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideJson(): Json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        encodeDefaults = true
    }

    @Provides
    @Singleton
    fun provideOkHttpClient(): OkHttpClient {
        return OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .retryOnConnectionFailure(true)
            .build()
    }

    @Provides
    @Singleton
    fun provideTubeDatabase(
        @ApplicationContext context: Context,
    ): TubeDatabase {
        return Room.databaseBuilder(
            context,
            TubeDatabase::class.java,
            TubeDatabase.DATABASE_NAME,
        )
            .addMigrations(TubeDatabase.MIGRATION_1_2)
            .build()
    }

    @Provides fun providePlaylistDao(db: TubeDatabase): PlaylistDao = db.playlistDao()
    @Provides fun provideSubscriptionDao(db: TubeDatabase): SubscriptionDao = db.subscriptionDao()
    @Provides fun provideHistoryDao(db: TubeDatabase): HistoryDao = db.historyDao()
    @Provides fun provideDownloadDao(db: TubeDatabase): DownloadDao = db.downloadDao()
    @Provides fun provideCacheMetadataDao(db: TubeDatabase): CacheMetadataDao = db.cacheMetadataDao()
    @Provides fun provideSponsorBlockDao(db: TubeDatabase): SponsorBlockDao = db.sponsorBlockDao()
    @Provides fun provideSearchHistoryDao(db: TubeDatabase): SearchHistoryDao = db.searchHistoryDao()

    @Provides
    @Singleton
    fun provideWorkManager(@ApplicationContext context: Context): WorkManager =
        WorkManager.getInstance(context)
}
