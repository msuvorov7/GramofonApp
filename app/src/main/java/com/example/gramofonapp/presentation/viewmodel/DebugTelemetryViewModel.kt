package com.example.gramofonapp.presentation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.cachedIn
import androidx.paging.map
import com.example.gramofonapp.data.db.PlayerDao
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class DebugTelemetryViewModel(
    private val playerDao: PlayerDao
) : ViewModel() {

    // Создаем Pager. Он будет запрашивать по 50 строк за раз.
    val pagedLogs: Flow<PagingData<String>> = Pager(
        config = PagingConfig(
            pageSize = 10,
            enablePlaceholders = false
        ),
        pagingSourceFactory = { playerDao.getPagedEvents() } // Передаем метод из DAO
    ).flow
        .map { pagingData ->
            // Превращаем Entity в строку прямо в потоке
            pagingData.map { it.toString() }
        }
        .cachedIn(viewModelScope) // Кэшируем в рамках ViewModel, чтобы при повороте экрана не качать заново
}
