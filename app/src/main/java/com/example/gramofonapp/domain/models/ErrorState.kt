package com.example.gramofonapp.domain.models

sealed class ErrorState {
    object None : ErrorState()

    data class PlayerError(
        val type: PlayerErrorType,
        val message: String,
        val originalException: Throwable? = null
    ) : ErrorState()

    data class GenericError(val message: String) : ErrorState()
}

sealed class PlayerErrorType {
    object Network : PlayerErrorType()
    object Format : PlayerErrorType()
    object Decoder : PlayerErrorType()
    object Generic : PlayerErrorType()
}
