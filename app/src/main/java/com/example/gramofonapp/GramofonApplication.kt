package com.example.gramofonapp

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import com.example.gramofonapp.di.appModule
import com.example.gramofonapp.utils.AudioAlbumArtFetcher
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin

class GramofonApplication : Application(), ImageLoaderFactory {
    override fun onCreate() {
        super.onCreate()

        startKoin {
            androidContext(this@GramofonApplication)
            modules(appModule)
        }
    }

    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .components {
                add(AudioAlbumArtFetcher.Factory()) // Регистрируем наш извлекатель обложек
            }
            .crossfade(true) // Плавное появление картинок
            .build()
    }
}
