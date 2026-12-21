package com.example.gramofonapp.presentation.screens

import android.annotation.SuppressLint
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.gramofonapp.domain.telemetry.RewardPoint
import com.example.gramofonapp.domain.telemetry.SessionSummary
import com.example.gramofonapp.presentation.components.RewardTimelineChart
import com.example.gramofonapp.presentation.viewmodel.DebugTelemetryViewModel
import org.koin.androidx.compose.koinViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@SuppressLint("ConstantLocale")
private val cardTimeFormat = SimpleDateFormat("dd MMM HH:mm:ss", Locale.getDefault())

@Composable
fun DebugTelemetryScreen(
    viewModel: DebugTelemetryViewModel = koinViewModel(),
    onClose: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    // Системный back сначала закрывает детали, потом экран
    BackHandler(enabled = state.detail != null) { viewModel.onBack() }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(modifier = Modifier.fillMaxSize().padding(top = 48.dp)) {
            val detail = state.detail
            if (detail == null) {
                SessionsHeader(onClose = onClose)
                SessionList(
                    sessions = state.sessions,
                    onSessionClick = viewModel::onSessionClicked,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                DetailHeader(summary = detail.summary, onBack = viewModel::onBack)
                SessionDetailView(
                    summary = detail.summary,
                    timeline = detail.timeline,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}

// ---------- Список сессий ----------

@Composable
private fun SessionsHeader(onClose: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("Smart Mix · Sessions", style = MaterialTheme.typography.titleLarge)
        IconButton(onClick = onClose) {
            Icon(Icons.Default.Close, contentDescription = "Close")
        }
    }
    Spacer(Modifier.height(16.dp))
}

@Composable
private fun SessionList(
    sessions: List<SessionSummary>,
    onSessionClick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (sessions.isEmpty()) {
        Box(modifier, contentAlignment = Alignment.Center) {
            Text(
                "Пока нет сессий с reward-событиями",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(sessions, key = { it.sessionId }) { summary ->
            SessionCard(summary = summary, onClick = { onSessionClick(summary.sessionId) })
        }
    }
}

@Composable
private fun SessionCard(summary: SessionSummary, onClick: () -> Unit) {
    val rewardColor = when {
        summary.avgReward >= 0f -> Color(0xFF43A047)
        else -> Color(0xFFE53935)
    }
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "Сессия · ${cardTimeFormat.format(Date(summary.startedAt))}",
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    formatDuration(summary.durationMs),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                StatBlock(
                    label = "Avg reward",
                    value = "%+.2f".format(summary.avgReward),
                    valueColor = rewardColor,
                )
                StatBlock(
                    label = "Skip rate",
                    value = "${(summary.skipRate * 100).toInt()}%",
                    valueColor = if (summary.skipRate > 0.5f) Color(0xFFE53935) else MaterialTheme.colorScheme.onSurface,
                )
                StatBlock(label = "Треков", value = summary.trackCount.toString())
            }

            // Визуальная полоса скипов
            LinearProgressIndicator(
                progress = { summary.skipRate },
                modifier = Modifier.fillMaxWidth().height(4.dp),
                color = Color(0xFFE53935).copy(alpha = 0.7f),
                trackColor = Color(0xFF43A047).copy(alpha = 0.35f),
            )
        }
    }
}

@Composable
private fun StatBlock(label: String, value: String, valueColor: Color = MaterialTheme.colorScheme.onSurface) {
    Column {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = valueColor)
    }
}

private fun formatDuration(ms: Long): String {
    val totalSec = ms / 1000
    val min = totalSec / 60
    val sec = totalSec % 60
    return if (min >= 60) "%dh %02dm".format(min / 60, min % 60) else "%d:%02d".format(min, sec)
}

// ---------- Детали сессии ----------

@Composable
private fun DetailHeader(summary: SessionSummary, onBack: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
        }
        Column {
            Text("Таймлайн наград", style = MaterialTheme.typography.titleMedium)
            Text(
                "${cardTimeFormat.format(Date(summary.startedAt))} · ${summary.trackCount} треков",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    Spacer(Modifier.height(8.dp))
}

@Composable
private fun SessionDetailView(
    summary: SessionSummary,
    timeline: List<RewardPoint>,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            RewardTimelineChart(
                points = timeline,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(220.dp)
                    .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(12.dp))
                    .padding(8.dp),
            )
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                LegendDot(Color(0xFF43A047), "reward ≥ 0")
                LegendDot(Color(0xFFE53935), "reward < 0 (скип)")
                LegendDot(MaterialTheme.colorScheme.primary, "MA(5) — тренд сходимости", filled = false)
            }
        }
        // Сырые точки для ML-инженера под графиком
        items(timeline.asReversed(), key = { it.timestamp }) { point ->
            Text(
                "${cardTimeFormat.format(Date(point.timestamp))}  reward = %+.3f".format(point.reward),
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace,
                color = if (point.reward >= 0f) Color(0xFF43A047) else Color(0xFFE53935),
            )
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String, filled: Boolean = true) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(
            Modifier
                .size(10.dp)
                .background(
                    if (filled) color else Color.Transparent,
                    shape = RoundedCornerShape(50),
                )
        )
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

