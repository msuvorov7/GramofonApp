package com.example.gramofonapp.player.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.core.app.NotificationCompat
import androidx.core.app.TaskStackBuilder
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaNotification
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.example.gramofonapp.MainActivity
import androidx.lifecycle.viewModelScope
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C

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
    private lateinit var notificationProvider: MediaNotification.Provider

    @RequiresApi(Build.VERSION_CODES.O)
    override fun onCreate() {
        super.onCreate()

//        createNotificationChannel()
//        startForeground(NOTIFICATION_ID, createInitialNotification())

        // Создаем атрибуты аудио (говорим системе, что мы играем музыку)
        val audioAttributes = AudioAttributes.Builder()
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .setUsage(C.USAGE_MEDIA)
            .build()

        player = ExoPlayer.Builder(this)
            .setAudioAttributes(audioAttributes, true)
            .build()

        mediaSession = MediaSession.Builder(this, player)
            .setId(SESSION_NAME)
            .setSessionActivity(createContentIntent())
            .build()

//        notificationProvider = DefaultMediaNotificationProvider
//            .Builder(this)
//            .setChannelId(CHANNEL_ID)
//            .setNotificationId(NOTIFICATION_ID)
//            .build()

//        setMediaNotificationProvider(notificationProvider)
    }

    private fun createInitialNotification(): Notification {
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(APPLICATION_NAME)
            .setContentText("Ожидание воспроизведения...")
            .build()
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

    @RequiresApi(Build.VERSION_CODES.O)
    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            APPLICATION_NAME,
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Music Player"
        }
        val manager = getSystemService(NotificationManager::class.java)
        manager?.createNotificationChannel(channel)
    }

    override fun onGetSession(
        controllerInfo: MediaSession.ControllerInfo
    ): MediaSession = mediaSession

//    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
//        super.onStartCommand(intent, flags, startId)
//        return START_STICKY
//    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = mediaSession.player
        if (!player.playWhenReady || player.mediaItemCount == 0) {
            // Если музыка на паузе — останавливаем сервис полностью
            stopSelf()
        }
        // Если музыка играет — ничего не делаем, она продолжит играть в фоне
    }

    override fun onDestroy() {
        mediaSession.release()
        player.release()
        super.onDestroy()
    }
}