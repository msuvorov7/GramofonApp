package com.example.gramofonapp.presentation.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.example.gramofonapp.presentation.viewmodel.IndexerUiState

@Composable
fun SmartMixBanner(
    title: String = "Smart Mix",
    subtitle: String = "Умный поток на основе ваших вкусов",
    icon: androidx.compose.ui.graphics.vector.ImageVector = Icons.Default.AutoAwesome,
    indexerState: IndexerUiState,
    onPlayClick: () -> Unit
) {
    // Правило активности: кнопка доступна всегда, КРОМЕ фазы Bootstrapping
    val isEnabled = indexerState !is IndexerUiState.Bootstrapping
    val contentAlpha = if (isEnabled) 1f else 0.55f

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .alpha(contentAlpha)
            // Делаем карточку кликабельной
            .clickable(
                enabled = isEnabled,
                role = Role.Button,
            ) { onPlayClick() },
        shape = RoundedCornerShape(16.dp),
        // Используем акцентные цвета темы
        color = MaterialTheme.colorScheme.primaryContainer,
        shadowElevation = 2.dp
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Иконка "Магии/ML"
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(36.dp)
                )

                Spacer(modifier = Modifier.width(16.dp))

                // Тексты
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                    )
                }

                // Иконка Play
                if (indexerState is IndexerUiState.Bootstrapping) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(24.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.PlayCircle,
                        contentDescription = "Play",
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(36.dp),
                    )
                }
            }

            // --- БЛОК ПРОГРЕССА ИНДЕКСАЦИИ ---
            when (indexerState) {
                is IndexerUiState.Bootstrapping -> {
                    Spacer(modifier = Modifier.height(12.dp))
                    Column(horizontalAlignment = Alignment.Start) {
                        Text(
                            text = "Собираю микс: ${indexerState.encoded}/${indexerState.minViable}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        LinearProgressIndicator(
                            progress = { indexerState.encoded.toFloat() / indexerState.minViable },
                            modifier = Modifier.fillMaxWidth(),
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            trackColor = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.2f)
                        )
                    }
                }

                is IndexerUiState.Running -> {
                    Spacer(modifier = Modifier.height(12.dp))
                    var shown by remember { mutableFloatStateOf(0f) }
                    val p = if (indexerState.budget > 0)
                        indexerState.encoded.toFloat() / indexerState.budget else 1f
                    if (p > shown) shown = p          // расширение бюджета не откатывает полосу
                    // Тихий индикатор (тонкая полоска), так как микс уже можно запустить
                    LinearProgressIndicator(
                        progress = { shown },
                        modifier = Modifier.fillMaxWidth().height(2.dp),
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.5f),
                        trackColor = Color.Transparent
                    )
                }

                IndexerUiState.Ready, IndexerUiState.Off -> {
                    // Ничего не рисуем
                }
            }
        }
    }
}
