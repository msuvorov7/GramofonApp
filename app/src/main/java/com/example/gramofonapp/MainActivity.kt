package com.example.gramofonapp

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.lifecycle.ViewModelProvider
import com.example.gramofonapp.data.db.PlayerDatabase
import com.example.gramofonapp.data.repository.LocalAudioRepository
import com.example.gramofonapp.data.media.ExoMusicPlayer
import com.example.gramofonapp.presentation.viewmodel.MusicPlayerFactory
import com.example.gramofonapp.presentation.viewmodel.MusicPlayerViewModel
import com.example.gramofonapp.presentation.screens.MainScreen


class MainActivity : ComponentActivity() {

    private lateinit var playerViewModel: MusicPlayerViewModel

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val db = PlayerDatabase.getDatabase(applicationContext)
        val playerDao = db.playerDao()
        playerViewModel = ViewModelProvider(
            this,
            MusicPlayerFactory(
                ExoMusicPlayer(application),
                LocalAudioRepository(contentResolver),
                playerDao,
            )
        )[MusicPlayerViewModel::class.java]

        setContent {
            MaterialTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    MainScreen(viewModel = playerViewModel)
                }
            }
        }
    }
}
