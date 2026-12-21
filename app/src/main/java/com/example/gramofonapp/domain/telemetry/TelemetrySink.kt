package com.example.gramofonapp.domain.telemetry

interface TelemetrySink {
    /**
     * Fire-and-forget: никогда не блокирует вызывающий поток и не бросает.
     * Доставка best-effort (lossy-буфер) — телеметрия не бизнес-данные.
     * Контракт «компоненты немые»: логировать разрешено только петле
     * актора сессии и граничным точкам activate/finalize.
     */
    fun log(event: TelemetryEvent)

    /**
     * Гарантирует запись всего, что было log() до вызова.
     * Suspend — вызывающий (finalize) готов подождать хвост сессии.
     */
    suspend fun flush()
}
