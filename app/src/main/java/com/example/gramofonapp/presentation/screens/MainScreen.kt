package com.example.gramofonapp.presentation.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.Waves
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.gramofonapp.domain.models.Track
import com.example.gramofonapp.domain.player.smartmix.TrackId
import com.example.gramofonapp.domain.player.vibesearch.SearchAnchor
import com.example.gramofonapp.presentation.components.ExpandableSearchBar
import com.example.gramofonapp.presentation.components.MiniPlayer
import com.example.gramofonapp.presentation.components.SmartMixBanner
import com.example.gramofonapp.presentation.components.TrackItem
import com.example.gramofonapp.presentation.viewmodel.MixUiState
import com.example.gramofonapp.presentation.viewmodel.MusicPlayerViewModel
import com.example.gramofonapp.presentation.viewmodel.PlayerUiState
import com.example.gramofonapp.utils.formatTotalDuration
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

    // РАЗВЕТВЛЕНИЕ UI
    if (hasPermission) {
        // --- ПРАВА ЕСТЬ: Рисуем наш плеер ---
        MusicPlayerContent(
            uiState = uiState,
            onSearchQueryChange = { viewModel.updateSearchQuery(it) },
            onTrackClick = { viewModel.playTrackFromList(it) },
            onTogglePlayback = { viewModel.togglePlayback() },
            onNext = { viewModel.next() },
            onPrev = { viewModel.previous() },
            onSmartMixClick = { viewModel.startSmartMix(seed = null) }, // Запуск без контекста
            onSmartMixFromTrack = { viewModel.startSmartMix(it) },
            onSmartMixFromVibe = { viewModel.startVibeMix(it)},
            onRandomPlaylistClick = {viewModel.startRandomPlaylist(seed = null)},
            onSeek = { viewModel.seekTo(it) },
            onLikeToggle = { trackId -> viewModel.toggleLike(TrackId(trackId)) },
            onDislikeClick = { viewModel.dislikeCurrent() },
            onLibraryLongClick = { showDebugScreen = true },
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
    onSmartMixFromTrack: (Track) -> Unit,
    onSmartMixFromVibe: (SearchAnchor) -> Unit,
    onRandomPlaylistClick: () -> Unit,
    onSeek: (Long) -> Unit,
    onLikeToggle: (Long) -> Unit,
    onDislikeClick: () -> Unit,
    onLibraryLongClick: () -> Unit
) {
    var showFullScreenPlayer by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current

    val isSearchActive = uiState.searchQuery.isNotBlank()
    val headerTitle = if (isSearchActive) "Результаты поиска" else "Локальная библиотека"

    val totalDurationText = remember(uiState.songs) {
        // Суммируем duration всех треков.
        // ВНИМАНИЕ: Если в Track.duration у тебя лежат МИЛЛИСЕКУНДЫ, раздели сумму на 1000!
        // Если лежат СЕКУНДЫ - оставляй как есть.
        val totalSeconds = uiState.songs.sumOf { it.duration.toLong() }
        formatTotalDuration(totalSeconds / 1_000)
    }
    // Создаем состояние списка
    val listState = rememberLazyListState()

    var searchValue by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(""))
    }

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
//            topBar = {
//                ExpandableSearchBar(
//                    query = uiState.searchQuery,
//                    onQueryChange = onSearchQueryChange,
//                    searchResults = uiState.songs,
//                    onTrackClick = onTrackClick
//                )
//            },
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
                    value = searchValue,
                    onValueChange = { newValue ->
                        searchValue = newValue              // ← локально, мгновенно, с курсором
                        onSearchQueryChange(newValue.text)  // ← наружу только текст, без трансформаций
                    },
                    label = { Text("dark synthwave с женским вокалом...") },
                    modifier = Modifier.padding(16.dp).fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    trailingIcon = {
                        if (searchValue.text.isNotEmpty()) {
                            IconButton(onClick = {
                                searchValue = TextFieldValue("")   // локальный сброс
                                onSearchQueryChange("")
                            }) {
                                Icon(Icons.Default.Clear, contentDescription = "Clear search")
                            }
                        }
                    }
                )
                SmartMixBanner(
                    title = if (isSearchActive) "Волна: ${uiState.searchQuery}" else "Smart Mix",
                    subtitle = if (isSearchActive) "Бесконечный поток по запросу" else "Умный поток на основе ваших вкусов",
                    icon = if (isSearchActive) Icons.Default.Waves else Icons.Default.AutoAwesome,
                    indexerState = uiState.indexer,
                    onPlayClick = {
                        focusManager.clearFocus()
                        if (isSearchActive) {
                            uiState.searchAnchor?.let { anchor ->
                                onSmartMixFromVibe(anchor)
                            }
                        } else {
                            onSmartMixClick()
                        }
                    }
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier.pointerInput(Unit) {
                            detectTapGestures(
                                onLongPress = {
                                    onLibraryLongClick()
                                }
                            )
                        }
                    ) {
                        Text(
                            text = headerTitle,
                            style = MaterialTheme.typography.titleMedium,
                        )
                        if (uiState.songs.isNotEmpty()) {
                            Text(
                                text = "${uiState.songs.size} • $totalDurationText",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
                            )
                        }
                    }
                    // КНОПКА СЛУЧАЙНОГО ПЛЕЙЛИСТА
                    IconButton(onClick = { onRandomPlaylistClick() }) {
                        Icon(
                            imageVector = Icons.Default.Shuffle,
                            contentDescription = "Shuffle All",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                LazyColumn(
                    state = listState,
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(bottom = 16.dp)
                ) {
                    items(
                        items = uiState.songs,
                        key = { it.id },
                        contentType = { "track" },
                    ){ song ->
                        TrackItem(
                            track = song,
                            onClick = {
                                focusManager.clearFocus()
                                onTrackClick(song)
                            },
                            onSmartMixFromHere = {
                                focusManager.clearFocus()
                                onSmartMixFromTrack(song) // Запуск ИИ с якорем
                            }
                        )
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
                    isLiked = uiState.isCurrentTrackLiked,
                    isDisliked = uiState.isCurrentTrackDisliked,
                    isSmartMixActive = uiState.mix is MixUiState.Active,
                    positionMs = uiState.positionMs,
                    onClose = { showFullScreenPlayer = false },
                    onTogglePlayback = onTogglePlayback,
                    onNext = onNext,
                    onPrev = onPrev,
                    onSeek = onSeek,
                    onLikeToggle = onLikeToggle,
                    onDislikeClick = onDislikeClick,
                )
            }
        }
    }
}
