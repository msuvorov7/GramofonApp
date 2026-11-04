package com.example.gramofonapp.presentation.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.gramofonapp.domain.models.Track
import com.example.gramofonapp.presentation.components.MiniPlayer
import com.example.gramofonapp.presentation.components.SmartMixBanner
import com.example.gramofonapp.presentation.components.TrackItem
import com.example.gramofonapp.presentation.viewmodel.MusicPlayerViewModel
import com.example.gramofonapp.presentation.viewmodel.PlayerUiState
import org.koin.androidx.compose.koinViewModel


@Composable
fun MainScreen(viewModel: MusicPlayerViewModel = koinViewModel()) {
    val context = LocalContext.current
    var showDebugScreen by remember { mutableStateOf(false) }
    val uiState by viewModel.uiState.collectAsState()

    // Определяем нужное разрешение в зависимости от версии Android
    val audioPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.READ_MEDIA_AUDIO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }

    // Состояние: есть ли у нас права прямо сейчас?
    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, audioPermission) == PackageManager.PERMISSION_GRANTED
        )
    }

    // Лаунчер для запроса прав
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        hasPermission = isGranted
        if (isGranted) {
            // Если пользователь только что дал права, заставляем ViewModel перечитать базу!
            viewModel.loadSongs()
        }
    }

    // При первом запуске экрана автоматически просим права, если их нет
    LaunchedEffect(Unit) {
        if (!hasPermission) {
            // Если прав нет - просим
            permissionLauncher.launch(audioPermission)
        } else {
            // Если права УЖЕ есть (пользователь дал их вчера) - сразу грузим базу!
            viewModel.loadSongs()
        }
    }

    // И добавь вызов checkLikeStatus, чтобы при смене трека сердечко обновлялось:
    LaunchedEffect(uiState.currentTrack) {
        uiState.currentTrack?.let { viewModel.checkLikeStatus(it.id) }
    }

    // РАЗВЕТВЛЕНИЕ UI
    if (hasPermission) {
        // --- ПРАВА ЕСТЬ: Рисуем наш плеер ---
        MusicPlayerContent(
            uiState = uiState,
            onSearchQueryChange = { viewModel.updateSearchQuery(it) },
            onTrackClick = { viewModel.createSongPlaylist(it) },
            onTogglePlayback = { viewModel.togglePlayback() },
            onNext = { viewModel.next() },
            onPrev = { viewModel.previous() },
//            onSmartMixClick = { viewModel.createRandomPlaylist() },
            onSmartMixClick = { viewModel.startSmartMix() },
            getPosition = { viewModel.getPosition() },
            getDuration = { viewModel.getDuration() },
            onSeek = { viewModel.seekTo(it) },
            onLikeToggle = { viewModel.toggleLike(it) },
            onLibraryLongClick = { showDebugScreen = true }
        )
    } else {
        PermissionDeniedScreen(
            audioPermission = audioPermission,
            onLaunchPermissionRequest = { permissionLauncher.launch(audioPermission) }
        )
    }
    AnimatedVisibility(
        visible = showDebugScreen,
        enter = slideInVertically(initialOffsetY = { it }),
        exit = slideOutVertically(targetOffsetY = { it })
    ) {
        // Экран теперь автономный, передаем только кнопку "Закрыть"
        DebugTelemetryScreen(
            onClose = { showDebugScreen = false }
        )
    }
}


@Composable
fun MusicPlayerContent(
    uiState: PlayerUiState,
    onSearchQueryChange: (String) -> Unit,
    onTrackClick: (Track) -> Unit,
    onTogglePlayback: () -> Unit,
    onNext: () -> Unit,
    onPrev: () -> Unit,
    onSmartMixClick: () -> Unit,
    getPosition: () -> Long,
    getDuration: () -> Long,
    onSeek: (Long) -> Unit,
    onLikeToggle: (Long) -> Unit,
    onLibraryLongClick: () -> Unit,
    ) {
    var showFullScreenPlayer by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current

    Box(
        modifier = Modifier
            .fillMaxSize()
//            .systemBarsPadding()
            .pointerInput(Unit) {
                detectTapGestures(onTap = { focusManager.clearFocus() })
            }
    ) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            bottomBar = {
                Box(modifier = Modifier.navigationBarsPadding()) {
                    MiniPlayer(
                        track = uiState.currentTrack,
                        isPlaying = uiState.isPlaying,
                        onTogglePlayback = { onTogglePlayback() },
                        onPlayerClick = {
                            focusManager.clearFocus()
                            showFullScreenPlayer = true
                        },
                        onNextClick = { onNext() },
                    )
                }
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier.fillMaxSize().padding(innerPadding)
            ) {
                OutlinedTextField(
                    value = uiState.searchQuery,
                    onValueChange = { onSearchQueryChange(it) },
                    label = { Text("dark synthwave с женским вокалом...") },
                    modifier = Modifier.padding(16.dp).fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp)
                )
                SmartMixBanner(
                    onPlayClick = {
                        focusManager.clearFocus()
                        onSmartMixClick()
                    }
                )
                Text(
                    text = "Локальная библиотека",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                        .pointerInput(Unit) {
                            detectTapGestures(
                                onLongPress = {
                                    onLibraryLongClick()
                                }
                            )
                        }
                )
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(bottom = 16.dp)
                ) {
                    items(uiState.songs) { song ->
                        TrackItem(track = song, onClick = {
                            focusManager.clearFocus()
                            onTrackClick(song)
                        })
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = showFullScreenPlayer && uiState.currentTrack != null,
            enter = slideInVertically(initialOffsetY = { it }),
            exit = slideOutVertically(targetOffsetY = { it })
        ) {
            uiState.currentTrack?.let { track ->
                FullScreenPlayer(
                    track = track,
                    isPlaying = uiState.isPlaying,
                    onClose = { showFullScreenPlayer = false },
                    onTogglePlayback = onTogglePlayback,
                    onNext = onNext,
                    onPrev = onPrev,
                    getPosition = getPosition,
                    getDuration = getDuration,
                    onSeek = onSeek,
                    isCurrentTrackLiked = uiState.isCurrentTrackLiked,
                    onLikeToggle = onLikeToggle,
                )
            }
        }
    }
}
