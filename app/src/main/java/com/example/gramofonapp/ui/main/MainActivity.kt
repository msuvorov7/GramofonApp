package com.example.gramofonapp.ui.main

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.annotation.OptIn
import androidx.annotation.RequiresApi
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.ViewModelProvider
import androidx.media3.common.util.UnstableApi
import com.example.gramofonapp.ui.artists.ArtistsFragment
import com.example.gramofonapp.data.audio.AudioFactory
import com.example.gramofonapp.data.repository.AudioRepository
import com.example.gramofonapp.data.audio.AudioViewModel
import com.example.gramofonapp.ui.ContentVPAdapter
import com.example.gramofonapp.player.service.MediaPlaybackService
import com.example.gramofonapp.player.ui.PlayerViewModel
import com.example.gramofonapp.R
import com.example.gramofonapp.ui.songs.SongsFragment
import com.example.gramofonapp.databinding.ActivityMainBinding
import com.google.android.material.tabs.TabLayoutMediator

class MainActivity : AppCompatActivity() {
    private lateinit var binding: ActivityMainBinding
    private lateinit var audioViewModel: AudioViewModel
    public lateinit var playerViewModel: PlayerViewModel
//    private val playerViewModel: PlayerViewModel by viewModels()

//    private val audioViewModel: AudioViewModel by viewModels()

    private val fragList = listOf(SongsFragment.Companion.newInstance(), ArtistsFragment.Companion.newInstance())
    private val fragTitle = listOf("Songs", "Artists")

    @OptIn(UnstableApi::class)
    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityMainBinding.inflate(layoutInflater)

        setContentView(binding.root)

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        val intent = Intent(this, MediaPlaybackService::class.java)
        startService(intent)

        if (requestPermissions()) {
            binding.headerTV.text = "Search"

            audioViewModel = ViewModelProvider(
                this,
                AudioFactory(application, AudioRepository())
            )[AudioViewModel::class.java]
            playerViewModel = ViewModelProvider(this)[PlayerViewModel::class.java]

            val contentVPAdapter = ContentVPAdapter(this, fragList)
            binding.fragmentPager.adapter = contentVPAdapter
            TabLayoutMediator(binding.footerLayout, binding.fragmentPager) { tab, pos ->
                tab.text = fragTitle[pos]
            }.attach()

            playerViewModel.playerPlayState.observe(this) {
                binding.playButton.text = if (it) "Pause" else "Play"
            }
            playerViewModel.currentTitle.observe(this) {
                binding.tvPlayingTitle.text = it
            }

            setupPlayButton()
            setupRandButton()
            setupNextButton()
            setupPrevButton()

        } else {
            Toast.makeText(this, "Permission denied", Toast.LENGTH_SHORT).show()
        }
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun requestPermissions(): Boolean {
        val mediaPermission = Manifest.permission.READ_MEDIA_AUDIO
        if (ContextCompat.checkSelfPermission(this, mediaPermission) == PackageManager.PERMISSION_GRANTED) {
            // permission granted
            return true
        } else {
            // request permission
            ActivityCompat.requestPermissions(this, arrayOf(mediaPermission), 1)
        }
        if (ContextCompat.checkSelfPermission(this, mediaPermission) == PackageManager.PERMISSION_GRANTED) {
            return true
        }
        return false
    }

    private fun setupPlayButton() {
        binding.playButton.setOnClickListener {
            playerViewModel.togglePlayback()
        }
    }

    private fun setupRandButton() {
        binding.randButton.setOnClickListener {
            playerViewModel.createRandomPlaylist(audioViewModel.songs)
        }
    }

    private fun setupNextButton() {
        binding.nextButton.setOnClickListener {
            playerViewModel.playNext()
        }
    }

    private fun setupPrevButton() {
        binding.prevButton.setOnClickListener {
            playerViewModel.playPrev()
        }
    }

}