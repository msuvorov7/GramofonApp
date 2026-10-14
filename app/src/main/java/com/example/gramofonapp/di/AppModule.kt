package com.example.gramofonapp.di

import com.example.gramofonapp.data.db.PlayerDatabase
import com.example.gramofonapp.data.media.ExoMusicPlayer
import com.example.gramofonapp.data.repository.LocalAudioRepository
import com.example.gramofonapp.domain.player.MusicPlayer
import com.example.gramofonapp.domain.repository.AudioRepository
import com.example.gramofonapp.presentation.viewmodel.MusicPlayerViewModel
import org.koin.android.ext.koin.androidContext
import org.koin.androidx.viewmodel.dsl.viewModel
import org.koin.dsl.module

val appModule = module {
    // База данных и DAO
    single { PlayerDatabase.getDatabase(androidContext()) }
    single { get<PlayerDatabase>().playerDao() }

    // Плеер и Репозиторий
    // get() заставляет Koin самому найти нужную зависимость
    single<MusicPlayer> { ExoMusicPlayer(androidContext()) }
    single<AudioRepository> { LocalAudioRepository(androidContext().contentResolver) }

    // ViewModel
    viewModel { MusicPlayerViewModel(get(), get(), get()) }
}

