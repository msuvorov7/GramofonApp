package com.example.gramofonapp.domain.player.smartmix

import android.util.Log
import com.example.gramofonapp.data.telemetry.ProfileStore
import com.example.gramofonapp.domain.models.Track
import com.example.gramofonapp.domain.player.vibesearch.SearchAnchor
import com.example.gramofonapp.domain.telemetry.Decision
import com.example.gramofonapp.domain.telemetry.QueueInvalidated
import com.example.gramofonapp.domain.telemetry.RewardObserved
import com.example.gramofonapp.domain.telemetry.SessionLifecycle
import com.example.gramofonapp.domain.telemetry.SessionPhase
import com.example.gramofonapp.domain.telemetry.TelemetrySink
import com.example.gramofonapp.utils.DispatcherProvider
import com.example.gramofonapp.utils.VectorMath
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.UUID


class SmartMixSessionImpl(
    private val agent: DefaultSmartMixAgent,
    private val mixQuery: MixQuery,
    private val gateway: MixQueueGateway,
    private val candidates: CandidateSource,
    private val rewardPolicy: RewardPolicy,
    private val telemetry: TelemetrySink,
    private val profileStore: ProfileStore,
    dispatchers: DispatcherProvider,
    private val playedWindowMax: Int = 20,
    private val recentRepeatRadius: Int,
    private val minViable: Int,
) : SmartMixSession, MixControl {

    private val sessionScope = CoroutineScope(SupervisorJob() + dispatchers.default.limitedParallelism(1))
    private val mailbox = Channel<MixMsg>(Channel.UNLIMITED)
    private val _state = MutableStateFlow<MixState>(MixState.Idle)
    override val state: StateFlow<MixState> = _state.asStateFlow()

    private var eventsJob: Job? = null
    private var sessionId: String? = null
    private var currentTrackId: TrackId? = null
    private var lastRationale: String? = null
    private val playedWindow = ArrayDeque<TrackId>()

    init {
        sessionScope.launch {
            for (msg in mailbox) {
                try { handle(msg) }
                catch (ce: CancellationException) { throw ce }
                catch (t: Throwable) {
                    telemetry.log(SessionLifecycle(sessionId ?: "-", SessionPhase.ERROR))
                    // петля живёт: одна ошибка не убивает актора
                }
            }
        }
    }

    override suspend fun activate(seed: Track?): Boolean {
        if (sessionId != null) return false
        if (candidates.size < minViable) {
            Log.d("SmartMixSession", "gate: ${candidates.size}/$minViable векторов — микс ещё рано")
            return false
        }
        Log.d("SmartMixSession", "Activating SmartMix...")
        Log.d("SmartMixSession", "Seed: ${seed?.title}")

        // Якорь: профиль из хранилища, совместимый по модели; иначе центроид
        val snapshot = profileStore.load()
            ?.takeIf { it.modelVersion == DefaultSmartMixAgent.MODEL_VERSION }
            ?: AgentSnapshot(
                candidates.centroid() ?: return false,
                DefaultSmartMixAgent.MODEL_VERSION, 0L,
            )
        agent.restore(snapshot)

        val startTrack: Track

        if (seed != null) {
            // Сценарий: волна по треку
            startTrack = seed
            // Мгновенно переносим Якорь Агента на вектор этого трека
            val seedVector = candidates.getVector(TrackId(seed.id))
            if (seedVector != null) {
                agent.setAnchor(seedVector)
                Log.d("SmartMixSession", "Wave started. Anchor set to seed track.")
            }
        } else {
            // Сценарий: Запуск SMART MIX
            // Якорь уже стоит на globalProfile (после restore).
            // Ищем ближайший к нему трек для старта.
            startTrack = candidates.nearest(agent.snapshot().preferenceVector, emptySet(), 7)
                .randomOrNull()?.track
                ?: return false
            Log.d("SmartMixSession", "Smart Mix started from Global Profile.")
        }

        Log.d("SmartMixSession", "Session ACTIVE. Start track: ${startTrack.title}")

        sessionId = UUID.randomUUID().toString()
        playedWindow.clear(); currentTrackId = null; lastRationale = null

        eventsJob = sessionScope.launch {
            gateway.events.collect { mailbox.trySend(MixMsg.Player(it)) }
        }
        mixQuery.seed(startTrack)
        telemetry.log(SessionLifecycle(sessionId!!, SessionPhase.ACTIVE))
        updateState()
        return true
    }

    override suspend fun activate(anchor: SearchAnchor): Boolean {
        if (sessionId != null || !candidates.isReady) return false

        Log.d("SmartMixSession", "Activating SmartMix from Vibe Search...")
        Log.d("SmartMixSession", "Vibe: ${anchor.label}")

        // 1. Восстанавливаем профиль (чисто для истории, Якорь мы сейчас перепишем)
        val snapshot = profileStore.load()
            ?.takeIf { it.modelVersion == DefaultSmartMixAgent.MODEL_VERSION }
            ?: AgentSnapshot(candidates.centroid() ?: return false, DefaultSmartMixAgent.MODEL_VERSION, 0L)
        agent.restore(snapshot)

        // 2. Ставим Якорь в вектор из поиска
        agent.setAnchor(anchor.embedding)

        // 3. Ищем ближайший трек к этому вектору для старта
        val startTrack = candidates.nearest(anchor.embedding, emptySet(), 5)
            .randomOrNull()?.track
            ?: return false

        sessionId = UUID.randomUUID().toString()
        playedWindow.clear()
        currentTrackId = null
        lastRationale = anchor.label // Сохраняем текст запроса для UI

        eventsJob = sessionScope.launch {
            gateway.events.collect { mailbox.trySend(MixMsg.Player(it)) }
        }

        mixQuery.seed(startTrack)
        telemetry.log(SessionLifecycle(sessionId!!, SessionPhase.ACTIVE))
        updateState()
        return true
    }

    override suspend fun deactivate() {
        Log.d("SmartMixSession", "Deactivating SmartMix...")
        val ack = CompletableDeferred<Unit>()
        mailbox.trySend(MixMsg.Shutdown(ack))
        ack.await()                    // финализация завершилась ДО возврата
        mailbox.close()
        sessionScope.cancel()
    }

    /** Для onCleared: не suspend, persist пройдёт в петле до её завершения. */
    override fun shutdown() {
        mailbox.trySend(MixMsg.Shutdown(CompletableDeferred()))
        mailbox.close()
    }

    override fun like() = sendFeedback { PlaybackEvent.Liked(it) }
    override fun dislike() = sendFeedback { PlaybackEvent.Disliked(it) }

    private fun sendFeedback(build: (TrackId) -> PlaybackEvent) {
        currentTrackId?.let { mailbox.trySend(MixMsg.Player(build(it))) }
    }

    private suspend fun handle(msg: MixMsg) = when (msg) {
        is MixMsg.Player -> onPlayback(msg.event)
        is MixMsg.Shutdown -> {
            try {
                finalize()
            } finally {
                msg.ack.complete(Unit) // Гарантированно освобождаем вызывающую сторону!
            }
        }
        is MixMsg.Feedback -> onPlayback(msg.event) // Лайки/Дизлайки тоже идут через onPlayback
    }

    private suspend fun onPlayback(e: PlaybackEvent) {
        if (sessionId == null) return               // хвост событий после смерти — игнор

        when (e) {
            is PlaybackEvent.Started -> {
                currentTrackId = e.trackId
                playedWindow.addLast(e.trackId)
                if (playedWindow.size > playedWindowMax) playedWindow.removeFirst()
                mixQuery.onTrackStarted(e.trackId)
            }

            is PlaybackEvent.Skipped, is PlaybackEvent.Completed,
            is PlaybackEvent.Liked, is PlaybackEvent.Disliked -> {
                if (e.trackId != currentTrackId) return

                val reward = rewardPolicy.calculateReward(e)
                candidates.getVector(e.trackId)?.let { agent.learn(e.trackId, it, reward) }
                telemetry.log(RewardObserved(sessionId!!, e, reward, lastRationale))

                val window: Set<TrackId> = playedWindow.toSet()
                val recent: Set<TrackId> = playedWindow.toList().takeLast(recentRepeatRadius).toSet()
                val decisions = if (reward.isNegative) mixQuery.replaceNext(window, recent)
                else mixQuery.ensureBuffered(window, recent)
                decisions.forEach { d ->
                    lastRationale = d.target.rationale
                    telemetry.log(Decision(sessionId!!, d.target, TrackId(d.chosen?.id ?: -1), d.target.isExploration))
                }
                if (reward.isNegative)
                    telemetry.log(QueueInvalidated(sessionId!!, "negative reward", decisions.size))
            }

            is PlaybackEvent.Failed ->
                telemetry.log(RewardObserved(sessionId!!, e, Reward(0f), null))
            // битый трек: reward 0, агента не двигаем — технический сбой ≠ музыкальный сигнал

            is PlaybackEvent.Progress -> Unit   // в конвейер не приходит
        }
        updateState()
    }

    private suspend fun finalize() {
        val sid = sessionId ?: return
        val anchorSnapshot = agent.snapshot()

        // Профиль — итог сессии: blend старого профиля к якорю (rate 0.5, договорённость)
        val old = profileStore.load()
        val newVector = if (old != null && old.modelVersion == anchorSnapshot.modelVersion) {
            val a = anchorSnapshot.preferenceVector
            VectorMath.normalize(Vec(a.size) { i ->
                old.preferenceVector[i] + 0.5f * (a[i] - old.preferenceVector[i])
            })
        } else anchorSnapshot.preferenceVector

        profileStore.save(AgentSnapshot(newVector, anchorSnapshot.modelVersion, System.currentTimeMillis()))
        Log.d("SmartMixSession", "Global Profile saved to DB.")

//        gateway.dropTail()
        eventsJob?.cancel()
        telemetry.log(SessionLifecycle("IDLE", SessionPhase.IDLE))
        telemetry.flush()                              // хвост сессии не теряется
        sessionId = null; currentTrackId = null
        _state.value = MixState.Idle
    }

    private fun updateState() {
        val sid = sessionId ?: return
        _state.value = MixState.Active(sid, mixQuery.tail, lastRationale)
    }
}
