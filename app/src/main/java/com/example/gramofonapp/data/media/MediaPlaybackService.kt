package com.example.gramofonapp.data.media

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.core.app.NotificationCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaNotification
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.example.gramofonapp.MainActivity

@UnstableApi
class MediaPlaybackService : MediaSessionService() {

    companion object {
        private const val NOTIFICATION_ID = 42
        private const val APPLICATION_NAME = "Gramofon"
        private const val SESSION_NAME = "GramofonSession"
        private const val CHANNEL_ID = "gramofon_channel"
    }

    private lateinit var player: ExoPlayer
    private lateinit var mediaSession: MediaSession

    @RequiresApi(Build.VERSION_CODES.O)
    override fun onCreate() {
        super.onCreate()

        createNotificationChannel()

        // Создаем атрибуты аудио (говорим системе, что мы играем музыку)
        val audioAttributes = AudioAttributes.Builder()
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .setUsage(C.USAGE_MEDIA)
            .build()

        player = ExoPlayer.Builder(this)
            .setAudioAttributes(audioAttributes, true)
            .build()
            .apply {
                repeatMode = Player.REPEAT_MODE_OFF
            }

        mediaSession = MediaSession.Builder(this, player)
            .setId(SESSION_NAME)
            .setSessionActivity(createContentIntent())
            .build()

        val notificationProvider = DefaultMediaNotificationProvider
            .Builder(this)
            .setChannelId(CHANNEL_ID)
            .setNotificationId(NOTIFICATION_ID)
            .build()
        setMediaNotificationProvider(notificationProvider)
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                APPLICATION_NAME,
                NotificationManager.IMPORTANCE_LOW
            )
            getSystemService(NotificationManager::class.java)?.createNotificationChannel(channel)
        }
    }

    private fun createContentIntent(): PendingIntent {
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or  // Запускает в новом task
                    Intent.FLAG_ACTIVITY_SINGLE_TOP   // Не создаёт дубликат
        }

        return PendingIntent.getActivity(
            this,
            0,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    override fun onGetSession(
        controllerInfo: MediaSession.ControllerInfo
    ): MediaSession = mediaSession

    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        Log.d("LifecycleDebug", "Service: onTaskRemoved called")
        val player = mediaSession.player

        if (player.playWhenReady) {
            Log.d("LifecycleDebug", "Service: Music is playing, surviving swipe")
            // МУЗЫКА ИГРАЕТ:
            // Мы ничего не делаем! Android оставит сервис работать в фоне (Foreground Service),
            // а виджет в шторке продолжит радовать пользователя.
        } else {
            Log.d("LifecycleDebug", "Service: Clearing items and stopping")
            // МУЗЫКА НА ПАУЗЕ:
            // Пользователь смахнул приложение, и музыка не играет.
            // Значит, мы ему больше не нужны. Убиваем сервис и прячем виджет.
            player.clearMediaItems()
            player.stop()
            mediaSession.release()
            stopSelf()
        }
    }

    override fun onDestroy() {
        Log.d("LifecycleDebug", "Service: onDestroy called")
        try {
            mediaSession.player.release()
            mediaSession.release()
        } catch (e: Exception) {
            // Игнорируем, если сессия уже была закрыта в onTaskRemoved
        }
        super.onDestroy()
    }
}