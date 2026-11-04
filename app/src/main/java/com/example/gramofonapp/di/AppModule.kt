package com.example.gramofonapp.di

import com.example.gramofonapp.data.db.PlayerDatabase
import com.example.gramofonapp.data.media.ExoMusicPlayer
import com.example.gramofonapp.data.media.TelemetryManager
import com.example.gramofonapp.data.ml.AudioEncoder
import com.example.gramofonapp.data.repository.LocalAudioRepository
import com.example.gramofonapp.domain.player.MusicPlayer
import com.example.gramofonapp.domain.player.SmartMixEngine
import com.example.gramofonapp.domain.repository.AudioRepository
import com.example.gramofonapp.presentation.viewmodel.DebugTelemetryViewModel
import com.example.gramofonapp.presentation.viewmodel.MusicPlayerViewModel
import org.koin.android.ext.koin.androidContext
import org.koin.androidx.viewmodel.dsl.viewModel
import org.koin.dsl.module

val appModule = module {
    // База данных и DAO
    single { PlayerDatabase.getDatabase(androidContext()) }
    single { get<PlayerDatabase>().playerDao() }

    // Репозиторий
    single<AudioRepository> { LocalAudioRepository(androidContext().contentResolver) }
    // RL agent
    single { SmartMixEngine() }
    // Audio Encoder
    single { AudioEncoder(androidContext()) }

    // Добавляем менеджер
    // get() заставляет Koin самому найти нужную зависимость
    single { TelemetryManager(get(), get()) }
    // Плеер
    single<MusicPlayer> { ExoMusicPlayer(androidContext(), get()) }

    // ViewModel
    viewModel { MusicPlayerViewModel(get(), get(), get(), get(), get()) }
    viewModel { DebugTelemetryViewModel(get()) }
}

