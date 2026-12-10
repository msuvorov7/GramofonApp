package com.example.gramofonapp.domain.player.smartmix

import com.example.gramofonapp.domain.models.Track
import com.example.gramofonapp.domain.player.vibesearch.SearchAnchor


/**
 * Жизненный цикл одной сессии Smart Mix.
 * Создаётся фабрикой при включении режима, умирает при выключении —
 * никогда не синглтон. Все вызовы потокобезопасны: внутренний актор
 * сериализует команды и события плеера.
 */
interface SmartMixSession : MixControl {

    /**
     * Включает микс: восстанавливает профиль, выбирает стартовый трек
     * (seed юзера или ближайший к якорю), заливает буфер.
     *
     * @return true — сессия активна; false — источник кандидатов не готов
     * (или коллекция пуста): UI обязан показать юзеру статус.
     * Одноразовая: повторный вызов на живой сессии вернёт false.
     */
    suspend fun activate(seed: Track? = null): Boolean
    suspend fun activate(anchor: SearchAnchor): Boolean

    /**
     * Штатное выключение. Suspend-гарантия: к моменту возврата выполнены
     * persist профиля, dropTail и flush телеметрии.
     */
    suspend fun deactivate()

    /**
     * Аварийное выключение для ViewModel.onCleared (не suspend).
     * Финализация выполняется в петле актора после возврата вызова —
     * persist не гарантирован к моменту возврата, но выполнится.
     */
    fun shutdown()
}
