package com.example.gramofonapp

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.memory.MemoryCache
import com.example.gramofonapp.di.appModule
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin


class GramofonApplication : Application(), ImageLoaderFactory {
    override fun onCreate() {
        super.onCreate()

        startKoin {
            androidContext(this@GramofonApplication)
            modules(appModule)
        }

        // ВРЕМЕННО, удалить в T5: smoke-прогон экстрактора
//        val koin = GlobalContext.get()
//        koin.get<CoroutineScope>(named("ApplicationScope")).launch {
//            ThumbnailSmokeTest(
//                repository = koin.get<AudioRepository>(),
//                store = koin.get<ThumbnailStore>(),
//                extractor = koin.get<ThumbnailExtractor>(),
//            ).run()
//        }
    }

    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .crossfade(true)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.15)
                    .build()
            }
            .build()
    }
}
