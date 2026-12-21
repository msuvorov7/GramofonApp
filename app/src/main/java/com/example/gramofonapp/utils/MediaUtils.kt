package com.example.gramofonapp.utils

import android.annotation.SuppressLint

@SuppressLint("DefaultLocale")
fun formatTime(ms: Long): String {
    val totalSeconds = ms / 1000
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return String.format("%d:%02d", minutes, seconds)
}

fun formatTotalDuration(totalSeconds: Long): String {
    if (totalSeconds == 0L) return "0 мин"

    val minutes = (totalSeconds / 60) % 60
    val hours = (totalSeconds / 3600) % 24
    val days = totalSeconds / 86400

    return buildString {
        if (days > 0) append("$days дн. ")
        if (hours > 0) append("$hours ч. ")
        if (minutes > 0 || (days == 0L && hours == 0L)) append("$minutes мин.")
    }.trim()
}
