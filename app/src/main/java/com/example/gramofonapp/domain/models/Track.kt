package com.example.gramofonapp.domain.models

data class Track(
    val id: Long,
    val title: String,
    val artist: String,
    val album: String?,
    val duration: Int,
    val uri: String
)