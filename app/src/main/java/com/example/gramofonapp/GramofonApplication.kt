package com.example.gramofonapp

import android.app.Application
import com.example.gramofonapp.di.appModule
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin

class GramofonApplication : Application() {
    override fun onCreate() {
        super.onCreate()

        startKoin {
            androidContext(this@GramofonApplication)
            modules(appModule)
        }
    }
}
