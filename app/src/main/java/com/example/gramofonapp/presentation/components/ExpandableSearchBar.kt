package com.example.gramofonapp.presentation.components

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.dp
import com.example.gramofonapp.domain.models.Track


@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExpandableSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    searchResults: List<Track>,
    onTrackClick: (Track) -> Unit,
    title: String = "Gramofon"
) {
    var isSearchActive by remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current

    // Создаем состояние списка
    val listState = rememberLazyListState()
    // Определяем, летит ли список прямо сейчас
    val isScrolling = listState.isScrollInProgress

    // Анимация перехода между режимами
    Crossfade(targetState = isSearchActive, label = "SearchAnimation") { active ->
        if (active) {
            // РЕЖИМ ПОИСКА
            SearchBar(
                query = query,
                onQueryChange = onQueryChange,
                onSearch = { focusManager.clearFocus() },
                active = true,
                onActiveChange = {
                    if (!it) {
                        isSearchActive = false
                        onQueryChange("") // Сбрасываем поиск при закрытии
                    }
                },
                placeholder = { Text("Трек, артист или вайб...") },
                leadingIcon = {
                    IconButton(onClick = {
                        isSearchActive = false
                        onQueryChange("")
                    }) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Back")
                    }
                },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { onQueryChange("") }) {
                            Icon(Icons.Default.Clear, contentDescription = "Clear")
                        }
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester)
            ) {
                // Здесь будут результаты поиска
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 80.dp) // Отступ под MiniPlayer
                ) {
                    items(searchResults) { track ->
                        TrackItem(
                            track = track,
                            isScrolling = isScrolling,
                            onClick = {
                                focusManager.clearFocus()
                                isSearchActive = false // Закрываем поиск после выбора
                                onQueryChange("")
                                onTrackClick(track)
                            },
                            onSmartMixFromHere = {
                                // Опционально: можно добавить запуск микса прямо из поиска
                            }
                        )
                    }
                }
            }

            // Автоматически ставим фокус на поле при открытии
            LaunchedEffect(Unit) {
                focusRequester.requestFocus()
            }
        } else {
            // РЕЖИМ ЗАГОЛОВКА
            TopAppBar(
                title = { Text(title, style = MaterialTheme.typography.titleLarge) },
                actions = {
                    IconButton(onClick = { isSearchActive = true }) {
                        Icon(Icons.Default.Search, contentDescription = "Search")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    }
}

