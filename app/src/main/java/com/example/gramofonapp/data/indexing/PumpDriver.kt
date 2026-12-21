package com.example.gramofonapp.data.indexing

/**
 * Управляет циклом pump'а. Дефолт = текущее поведение (while(step()) yield()).
 * Инжектится, чтобы оркестратор мог вставить чередование lane'ов внутрь цикла,
 * не зная о внутренностях индексера.
 */
fun interface PumpDriver {
    /** drive получает step(); вызывает его, пока считает нужным. */
    suspend fun drive(step: suspend () -> Boolean)
}