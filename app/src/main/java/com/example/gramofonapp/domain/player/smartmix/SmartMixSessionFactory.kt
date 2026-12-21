package com.example.gramofonapp.domain.player.smartmix

import com.example.gramofonapp.data.telemetry.ProfileStore
import com.example.gramofonapp.domain.telemetry.TelemetrySink
import com.example.gramofonapp.utils.DispatcherProvider


/**
 * Собирает per-session объекты (Agent, MixQuery, Session) поверх
 * singleton-инфраструктуры. VM и DI видят только SmartMixSession —
 * SmartMixSessionImpl нигде снаружи не упоминается.
 */
class SmartMixSessionFactory(
    private val gateway: MixQueueGateway,
    private val candidates: CandidateSource,
    private val rewardPolicy: RewardPolicy,
    private val telemetry: TelemetrySink,
    private val profileStore: ProfileStore,
    private val indexer: MixIndexer,
    private val dispatchers: DispatcherProvider,
    private val tuning: MixTuning,
) {
    fun create(librarySize: Int): SmartMixSession {
        // ИНВАРИАНТ: ровно один агент на сессию. Один экземпляр делится
        // между MixQuery (proposeTarget) и сессией (learn). Два агента =
        // микс «не учится» без единого краша — якорь двигается в одном
        // экземпляре, а выбор идёт по другому.
        val agent = DefaultSmartMixAgent(
            learningRate = tuning.learningRate,
            epsilon = tuning.epsilon,
            noiseRadius = tuning.noiseRadius,
        )

        return SmartMixSessionImpl(
            agent = agent,
            mixQuery = MixQuery(
                gateway = gateway,
                agent = agent,          // тот же экземпляр
                candidates = candidates,
                onPoolExhausted = { indexer.expand() },
                bufferMin = tuning.bufferMin,
                topK = tuning.topK,
                diversityK = tuning.mixDiversityK,
            ),
            gateway = gateway,
            candidates = candidates,
            rewardPolicy = rewardPolicy,
            telemetry = telemetry,
            profileStore = profileStore,
            dispatchers = dispatchers,
            playedWindowMax = tuning.playedWindowMax,
            recentRepeatRadius = tuning.recentRepeatRadius,
            minViable = minOf(tuning.minViable, librarySize).coerceAtLeast(1),
        )
    }
}
