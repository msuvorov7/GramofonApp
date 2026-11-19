package com.example.gramofonapp.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Waves
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.gramofonapp.domain.models.Track
import com.example.gramofonapp.utils.AudioCoverRequest

@Composable
fun TrackItem(
    track: Track,
    isScrolling: Boolean,
    onClick: () -> Unit,
    onSmartMixFromHere: () -> Unit
    ) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Обложка или заглушка
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(8.dp)) // Закругляем углы картинке
                .background(Color.LightGray.copy(alpha = 0.3f)),
            contentAlignment = Alignment.Center
        ) {
            // Если список летит, мы даже не пытаемся вызвать AsyncImage.
            // Показываем заглушку (ноту).
            if (isScrolling) {
                Icon(
                    imageVector = Icons.Default.MusicNote,
                    contentDescription = "Loading...",
                    tint = Color.Gray
                )
            } else {
                // Когда скролл остановился - грузим картинку
                AsyncImage(
                    model = AudioCoverRequest(track.uri), // Просто передаем строку URI! Coil сделает всё сам.
                    contentDescription = "Album Art",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                    // Заглушка, если картинки нет или она грузится
                    error = rememberVectorPainter(Icons.Default.MusicNote),
                    fallback = rememberVectorPainter(Icons.Default.MusicNote)
                )
            }
        }

        Spacer(modifier = Modifier.width(16.dp))

        // Тексты (оставляем без изменений)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = track.artist,
                style = MaterialTheme.typography.bodyMedium,
                color = Color.Gray,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        // Иконка Smart Mix прямо в строке
        IconButton(onClick = onSmartMixFromHere) {
            Icon(
                imageVector = Icons.Default.Waves, // Иконка "Волны"
                contentDescription = "Smart Mix from this track",
                // Красим в акцентный цвет (тот же, что и у большого баннера)
                tint = MaterialTheme.colorScheme.primary
            )
        }
    }
}