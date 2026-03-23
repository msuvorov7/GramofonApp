package com.example.gramofonapp.player.model

data class Track(
    val id: Long,
    val title: String,
    val artist: String,
    val album: String?,
    val duration: Int,
    val uri: String
)

data class TrackInfo(
    val title: String,
    val artist: String
)
