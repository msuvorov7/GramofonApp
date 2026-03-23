package com.example.gramofonapp

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.annotation.OptIn
import androidx.annotation.RequiresApi
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.media3.common.util.UnstableApi
import com.example.gramofonapp.data.repository.AudioRepositoryFactory
import com.example.gramofonapp.databinding.ActivityMainBinding
import com.example.gramofonapp.player.domain.ExoMusicPlayer
import com.example.gramofonapp.player.domain.PlaylistManager
import com.example.gramofonapp.player.ui.AudioSource
import com.example.gramofonapp.player.model.ErrorState
import com.example.gramofonapp.player.ui.MusicPlayerFactory
import com.example.gramofonapp.player.ui.MusicPlayerViewModel
import com.example.gramofonapp.ui.ContentVPAdapter
import com.example.gramofonapp.ui.artists.ArtistsFragment
import com.example.gramofonapp.ui.songs.SongsFragment
import com.google.android.material.tabs.TabLayoutMediator
import kotlinx.coroutines.launch

//emulator -avd "Pixel_8a" -writable-system

@UnstableApi
class MainActivity : AppCompatActivity() {
    private lateinit var binding: ActivityMainBinding
    private lateinit var playerViewModel: MusicPlayerViewModel
    private val fragList = listOf(
        SongsFragment.newInstance(),
        ArtistsFragment.newInstance()
    )
    private val fragTitle = listOf(
        "Songs",
        "Artists",
    )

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

        val repositoryFactory = AudioRepositoryFactory(
            contentResolver = contentResolver,
            baseUrl = "https://functions.yandexcloud.net/"
        )

        playerViewModel = ViewModelProvider(
            this,
            MusicPlayerFactory(
                ExoMusicPlayer(application),
                PlaylistManager(),
                repositoryFactory,
            )
        )[MusicPlayerViewModel::class.java]

        if (requestPermissions()) {
            binding.headerTV.text = "Search"

            val contentVPAdapter = ContentVPAdapter(this, fragList)
            binding.fragmentPager.adapter = contentVPAdapter
            TabLayoutMediator(binding.footerLayout, binding.fragmentPager) { tab, pos ->
                tab.text = fragTitle[pos]
            }.attach()

            Log.d("MainActivity", "onCreate - ViewModel hash: ${playerViewModel.hashCode()}")

            setupPlayButton()
            setupOrderButton()
            setupRandButton()
            setupSwitchRepoButton()
            setupNextButton()
            setupPrevButton()
            setupErrorStateHandler()

        } else {
            Toast.makeText(this, "Permission denied", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onStart() {
        super.onStart()
        Log.d("Main Activity", "onStart")
        // Подписываемся на состояния при каждом выходе на передний план
        observePlayerState()
        Log.d("MainActivity", "onStart - ViewModel hash: ${playerViewModel.hashCode()}")
    }

    override fun onPause() {
        super.onPause()
        Log.d("MainActivity", "onPause - ViewModel hash: ${playerViewModel.hashCode()}")
    }

    override fun onResume() {
        super.onResume()
        Log.d("MainActivity", "onResume - ViewModel hash: ${playerViewModel.hashCode()}")
    }

    override fun onDestroy() {
        super.onDestroy()
        Log.d("MainActivity", "onDestroy - ViewModel hash: ${playerViewModel.hashCode()}")
    }

    @SuppressLint("RepeatOnLifecycleWrongUsage")
    private fun observePlayerState() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                playerViewModel.currentTrack.collect { state ->
                    binding.tvPlayingTitle.text = state?.title.orEmpty()
                }
            }
        }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                playerViewModel.isPlaying.collect { state ->
                    binding.playButton.text = if (state) "Pause" else "Play"
                }
            }
        }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                playerViewModel.currentSource.collect { state ->
                    binding.switchRepoButton.text = if (state == AudioSource.LOCAL) "Remote" else "Local"
                }
            }
        }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                playerViewModel.isLoading.collect { isLoading ->
                    // Блокируем кнопки смены репозитория и управления плейлистом во время загрузки
                    binding.switchRepoButton.isEnabled = !isLoading
                    binding.orderButton.isEnabled = !isLoading
                    binding.randButton.isEnabled = !isLoading

                    // Опционально: можно менять текст или прозрачность, чтобы пользователь видел, что идет загрузка
                    if (isLoading) {
                        binding.headerTV.text = "Loading..."
                        binding.switchRepoButton.alpha = 0.5f
                    } else {
                        binding.headerTV.text = "Search"
                        binding.switchRepoButton.alpha = 1.0f
                    }
                }
            }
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
            playerViewModel.createRandomPlaylist()
        }
    }

    private fun setupSwitchRepoButton() {
        binding.switchRepoButton.setOnClickListener {
            playerViewModel.switchRepo()
        }
    }

    private fun setupOrderButton() {
        binding.orderButton.setOnClickListener {
            playerViewModel.createOrderPlaylist()
        }
    }

    private fun setupNextButton() {
        binding.nextButton.setOnClickListener {
            playerViewModel.next()
        }
    }

    private fun setupPrevButton() {
        binding.prevButton.setOnClickListener {
            playerViewModel.previous()
        }
    }

    private fun setupErrorStateHandler() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                playerViewModel.errorState.collect { error ->
                    when (error) {
                        ErrorState.None -> {}
                        is ErrorState.PlayerError -> showError(error.message)
                        is ErrorState.RepositoryError -> showError(error.message)
                        is ErrorState.PlaylistError -> showError(error.message)
                        is ErrorState.GenericError -> showError(error.message)
                    }
                }
            }
        }
    }

    private suspend fun showError(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
//        binding.tvPlayingTitle.text = message
        playerViewModel.clearError()
    }

}