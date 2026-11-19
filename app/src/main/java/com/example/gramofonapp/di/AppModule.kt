package com.example.gramofonapp.di

import com.example.gramofonapp.data.db.PlayerDatabase
import com.example.gramofonapp.data.media.ExoPlayerAdapter
import com.example.gramofonapp.data.media.PcmDecoder
import com.example.gramofonapp.data.ml.EmbeddingModel
import com.example.gramofonapp.data.ml.LiteRtTextEncoder
import com.example.gramofonapp.data.repository.LocalAudioRepository
import com.example.gramofonapp.data.telemetry.ProfileStore
import com.example.gramofonapp.data.telemetry.RoomProfileStore
import com.example.gramofonapp.data.telemetry.RoomTelemetryReader
import com.example.gramofonapp.data.telemetry.RoomTelemetrySink
import com.example.gramofonapp.domain.player.smartmix.CandidateSource
import com.example.gramofonapp.domain.player.smartmix.DefaultCandidateSource
import com.example.gramofonapp.domain.player.smartmix.DefaultRewardPolicy
import com.example.gramofonapp.domain.player.smartmix.MixQueueGateway
import com.example.gramofonapp.domain.player.smartmix.MixTuning
import com.example.gramofonapp.domain.player.smartmix.PlaybackControl
import com.example.gramofonapp.domain.player.smartmix.RewardPolicy
import com.example.gramofonapp.domain.player.smartmix.SmartMixSessionFactory
import com.example.gramofonapp.domain.player.vibesearch.DefaultLexicalSearcher
import com.example.gramofonapp.domain.player.vibesearch.DefaultSemanticSearcher
import com.example.gramofonapp.domain.player.vibesearch.LexicalSearcher
import com.example.gramofonapp.domain.player.vibesearch.SemanticSearcher
import com.example.gramofonapp.domain.player.vibesearch.TextEmbedder
import com.example.gramofonapp.domain.player.vibesearch.VibeSearchEngine
import com.example.gramofonapp.domain.repository.AudioRepository
import com.example.gramofonapp.domain.repository.RoomTrackStateRepository
import com.example.gramofonapp.domain.repository.TrackStateRepository
import com.example.gramofonapp.domain.telemetry.TelemetryReader
import com.example.gramofonapp.domain.telemetry.TelemetrySink
import com.example.gramofonapp.presentation.viewmodel.DebugTelemetryViewModel
import com.example.gramofonapp.presentation.viewmodel.MusicPlayerViewModel
import com.example.gramofonapp.utils.DefaultDispatcherProvider
import com.example.gramofonapp.utils.DispatcherProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.koin.android.ext.koin.androidContext
import org.koin.androidx.viewmodel.dsl.viewModel
import org.koin.core.qualifier.named
import org.koin.dsl.module
import org.koin.dsl.onClose

// Квалификатор для app-scope (переживает сессии, живёт пока приложение)
val ApplicationScope = named("ApplicationScope")


val appModule = module {

    // ---------- 1. База данных ----------
    single { PlayerDatabase.getDatabase(androidContext()) }
    single { get<PlayerDatabase>().playerDao() }

    // ---------- 2. Корутины (общие) ----------
    single(qualifier = ApplicationScope) {
        CoroutineScope(SupervisorJob() + Dispatchers.Default)
    }
    single<DispatcherProvider> { DefaultDispatcherProvider() }

    // ---------- 3. ML-инфраструктура ----------
    single { PcmDecoder(androidContext()) }
    single { EmbeddingModel(androidContext()) } // TFLite-интерпретатор

    // ---------- 4. Плеер: один адаптер, два интерфейса ----------
    single {
        ExoPlayerAdapter(androidContext())
    }.onClose { it?.release() }
    single<PlaybackControl> { get<ExoPlayerAdapter>() }
    single<MixQueueGateway> { get<ExoPlayerAdapter>() }

    // ---------- 5. Репозитории и сторы ----------
    single<AudioRepository> { LocalAudioRepository(androidContext().contentResolver) }
    single<TrackStateRepository> { RoomTrackStateRepository(get()) }
    single<ProfileStore> { RoomProfileStore(get()) }

    // ---------- 6. Телеметрия ----------
    single<TelemetrySink> { RoomTelemetrySink(get(), get(qualifier = ApplicationScope)) }
    single<TelemetryReader> { RoomTelemetryReader(get()) }

    // ---------- 7. Smart Mix (ядро) ----------
    single<CandidateSource> { DefaultCandidateSource(get(), get()) }
    single<RewardPolicy> { DefaultRewardPolicy }          // stateless — можно шарить
    single { MixTuning() }                                // все ручки бандита в одном месте
    single { SmartMixSessionFactory(get(), get(), get(), get(), get(), get(), get()) }
    // ВАЖНО: SmartMixSession здесь НЕ регистрируется.
    // Сессии создаёт фабрика: startSmartMix() → create().activate(seed)

    // ---------- 8. VibeSearch ----------
    single<TextEmbedder> { LiteRtTextEncoder(androidContext(), get()) }
        .onClose { it?.close() }
    single<LexicalSearcher> { DefaultLexicalSearcher() }
    single<SemanticSearcher> { DefaultSemanticSearcher(get(), get()) }
    single { VibeSearchEngine(lexical = get(), semantic = get()) }

    // ---------- 9. ViewModels ----------
    viewModel {
        MusicPlayerViewModel(
            playback = get(),
            audioRepository = get(),
            trackStateRepository = get(),
            candidates = get(),
            mixSessionFactory = get(),
//            vibeSearchUseCase = get(),
            vibeSearchEngine = get(),
        )
    }
    viewModel { DebugTelemetryViewModel(get()) }
}
