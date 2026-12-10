package com.lockin.app.di

import androidx.room.Room
import com.lockin.app.data.local.AppDatabase
import com.lockin.app.data.local.DatabaseInitializer
import com.lockin.app.data.preferences.LockInPreferences
import com.lockin.app.service.AppUpdateManager
import com.lockin.app.service.CloudAccountBackupManager
import com.lockin.app.service.EnglishSpeechTranscriber
import com.lockin.app.service.GeminiAiCoach
import com.lockin.app.service.GitHubSyncManager
import com.lockin.app.service.OralAudioRecorder
import com.lockin.app.service.PdfAndDocumentManager
import com.lockin.app.service.ScholarshipFeedUpdater
import com.lockin.app.ui.MainViewModel
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import org.koin.android.ext.koin.androidContext
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module
import java.util.concurrent.TimeUnit

val appModule = module {
    single {
        Json {
            ignoreUnknownKeys = true
            isLenient = true
            encodeDefaults = true
        }
    }
    single {
        Room.databaseBuilder(
            androidContext(),
            AppDatabase::class.java,
            "lockin_scholarship.db"
        )
            // Zero-data-loss policy: NEVER fallbackToDestructiveMigration() on production upgrades
            .addMigrations(*AppDatabase.MIGRATIONS)
            .build()
    }
    single { LockInPreferences(androidContext()) }
    single { DatabaseInitializer(androidContext(), get(), get(), get()) }
    single {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .build()
    }
    single { PdfAndDocumentManager(androidContext(), get()) }
    single { OralAudioRecorder(androidContext()) }
    single { EnglishSpeechTranscriber(androidContext()) }
    single { GitHubSyncManager(get(), get()) }
    single { ScholarshipFeedUpdater(get(), get()) }
    single { CloudAccountBackupManager(androidContext(), get(), get(), get()) }
    single { AppUpdateManager(androidContext(), get(), get(), get(), get(), get()) }
    single { GeminiAiCoach(get(), get()) }

    viewModel { MainViewModel(androidContext(), get(), get(), get(), get(), get(), get(), get(), get(), get(), get(), get()) }
}
