package com.example.gramofonapp.player.model

import com.example.gramofonapp.player.ui.AudioSource

sealed class ErrorState {
    object None : ErrorState()

    data class PlayerError(
        val type: PlayerErrorType,
        val message: String,
        val originalException: Throwable? = null
    ) : ErrorState()

    data class RepositoryError(
        val source: AudioSource,
        val type: RepositoryErrorType,
        val message: String
    ) : ErrorState()

    data class PlaylistError(
        val operation: PlaylistOperation,
        val message: String
    ) : ErrorState()

    data class GenericError(val message: String) : ErrorState()
}

sealed class PlayerErrorType {
    object Network : PlayerErrorType()
    object Format : PlayerErrorType()
    object Decoder : PlayerErrorType()
    object Generic : PlayerErrorType()
}

sealed class RepositoryErrorType {
    object Network : RepositoryErrorType()
    object Timeout : RepositoryErrorType()
    object DataCorruption : RepositoryErrorType()
    object Generic : RepositoryErrorType()
}

sealed class PlaylistOperation {
    object Add : PlaylistOperation()
    object Remove : PlaylistOperation()
    object Load : PlaylistOperation()
    object Generic : PlaylistOperation()
}