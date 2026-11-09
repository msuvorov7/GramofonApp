package com.example.gramofonapp.presentation.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.ThumbDown
import androidx.compose.material.icons.outlined.ThumbDown
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.gramofonapp.domain.models.Track
import com.example.gramofonapp.utils.AudioCoverRequest
import com.example.gramofonapp.utils.formatTime


@Composable
fun FullScreenPlayer(
    track: Track,
    isPlaying: Boolean,
    isLiked: Boolean,
    isDisliked: Boolean,
    isSmartMixActive: Boolean,
    positionMs: Long,
    onClose: () -> Unit,
    onTogglePlayback: () -> Unit,
    onNext: () -> Unit,
    onPrev: () -> Unit,
    onSeek: (Long) -> Unit,
    onLikeToggle: (Long) -> Unit,
    onDislikeClick: () -> Unit
) {
    var isDragging by remember { mutableStateOf(false) }
    var sliderPosition by remember { mutableStateOf(0L) }
    val currentDisplayPosition = if (isDragging) sliderPosition else positionMs
    val durationMs = track.duration.toLong().takeIf { it > 0 } ?: 1L

    // Занимаем весь экран и ставим сплошной фон, чтобы перекрыть список
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 48.dp, bottom = 24.dp), // Отступы для статус-бара и жестов
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Кнопка "Свернуть" (в левом верхнем углу)
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
                IconButton(onClick = onClose, modifier = Modifier.padding(8.dp)) {
                    Icon(imageVector = Icons.Default.KeyboardArrowDown, contentDescription = "Close", modifier = Modifier.size(32.dp))
                }
            }

            // Большая "Обложка альбома" (пока заглушка)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 32.dp, vertical = 16.dp)
                    .aspectRatio(1f)
                    // 1. Сначала добавляем красивую тень (shadow)
                    .shadow(
                        elevation = 24.dp,
                        shape = RoundedCornerShape(32.dp), // Сильное закругление
                        spotColor = Color.Black.copy(alpha = 0.5f)
                    )
                    // 2. Затем обрезаем саму картинку под эту форму
                    .clip(RoundedCornerShape(32.dp))
                    .background(Color.LightGray.copy(alpha = 0.2f)),
                contentAlignment = Alignment.Center
            ) {
                AsyncImage(
                    model = AudioCoverRequest(track.uri),
                    contentDescription = "Album Art",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                    // Заглушка, если картинки нет или она грузится
                    error = rememberVectorPainter(Icons.Default.MusicNote),
                    fallback = rememberVectorPainter(Icons.Default.MusicNote)
                )
            }

            Spacer(modifier = Modifier.height(32.dp))

            // Блок с названием и лайком
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween // Разносим тексты и кнопки
            ) {
                // Тексты (Название и Артист)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.headlineMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = track.artist,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // Блок с иконками
                Row {
                    // Кнопка "Не то" (Дизлайк)
                    if (isSmartMixActive) {
                        IconButton(onClick = onDislikeClick) {
                            Icon(
                                imageVector = if (isDisliked) Icons.Filled.ThumbDown else Icons.Outlined.ThumbDown,
                                contentDescription = "Dislike",
                                tint = if (isDisliked) MaterialTheme.colorScheme.error
                                else MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
                                modifier = Modifier.size(28.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                    }

                    // Кнопка Лайк
                    IconButton(onClick = { onLikeToggle(track.id) }) {
                        Icon(
                            imageVector = if (isLiked) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                            contentDescription = "Like",
                            tint = if (isLiked) Color.Red else MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.size(32.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.weight(1f)) // Выталкиваем кнопки вниз

            // --- ПОЛЗУНОК ПРОГРЕССА ---
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp)) {
                androidx.compose.material3.Slider(
                    // Считаем прогресс от 0.0 до 1.0
                    value = (currentDisplayPosition.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f),
                    onValueChange = { sliderValue ->
                        sliderPosition = (sliderValue * durationMs).toLong()
                    },
                    onValueChangeFinished = {
                        onSeek(sliderPosition) // Отправляем команду перемотки
                    },
                    modifier = Modifier.fillMaxWidth()
                )

                // Время (0:00 / 3:45)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    // Показываем текущую позицию
                    Text(formatTime(currentDisplayPosition), style = MaterialTheme.typography.labelMedium)
                    // Показываем общую длительность
                    Text(formatTime(durationMs), style = MaterialTheme.typography.labelMedium)
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Кнопки управления (Prev, Play/Pause, Next)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onPrev) {
                    Icon(imageVector = Icons.Default.SkipPrevious, contentDescription = "Prev", modifier = Modifier.size(48.dp))
                }

                // Главная кнопка Play/Pause (делаем её больше остальных)
                IconButton(onClick = onTogglePlayback, modifier = Modifier.size(80.dp)) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = "Play/Pause",
                        modifier = Modifier.size(64.dp)
                    )
                }

                IconButton(onClick = onNext) {
                    Icon(imageVector = Icons.Default.SkipNext, contentDescription = "Next", modifier = Modifier.size(48.dp))
                }
            }

            Spacer(modifier = Modifier.height(32.dp))
        }
    }
}