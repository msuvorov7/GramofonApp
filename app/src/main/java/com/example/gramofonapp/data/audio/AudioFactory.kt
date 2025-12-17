package com.example.gramofonapp.data.audio

import android.app.Application
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.example.gramofonapp.data.repository.AudioRepository

class AudioFactory(
    val application: Application, val audioRepository: AudioRepository
): ViewModelProvider.AndroidViewModelFactory(application) {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        return AudioViewModel(application, audioRepository) as T
    }
}