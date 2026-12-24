package com.turbobrowser.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat

class BackgroundPlayService : Service() {

    private var wakeLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null

    private var currentTitle: String = "YouTube Music"
    private var currentArtist: String = "Background audio active"
    private var currentIsPlaying: Boolean = true
    private var isMusicMode: Boolean = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                mediaCommandListener?.invoke(ACTION_STOP)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_PREV -> {
                mediaCommandListener?.invoke(ACTION_PREV)
                return START_STICKY
            }
            ACTION_TOGGLE -> {
                mediaCommandListener?.invoke(ACTION_TOGGLE)
                return START_STICKY
            }
            ACTION_NEXT -> {
                mediaCommandListener?.invoke(ACTION_NEXT)
                return START_STICKY
            }
        }

        if (intent != null) {
            val t = intent.getStringExtra(EXTRA_TITLE)
            val a = intent.getStringExtra(EXTRA_ARTIST)
            if (!t.isNullOrBlank()) {
                currentTitle = t
                currentArtist = a.orEmpty().ifBlank { "YouTube Music · Ad-Free" }
                isMusicMode = intent.getBooleanExtra(EXTRA_IS_MUSIC, false)
                currentIsPlaying = intent.getBooleanExtra(EXTRA_IS_PLAYING, true)
            } else {
                isMusicMode = intent.getBooleanExtra(EXTRA_IS_MUSIC, false)
                currentTitle = getString(R.string.app_name)
                currentArtist = "Background audio active — tap to return"
                currentIsPlaying = true
            }
        }

        ensureNotificationChannel()
        val notification = buildNotification()

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        } catch (_: Exception) {
            stopSelf()
            return START_NOT_STICKY
        }

        acquireLocks()
        return START_STICKY
    }

    private fun acquireLocks() {
        try {
            if (wakeLock?.isHeld != true) {
                val pm = getSystemService(POWER_SERVICE) as? PowerManager
                wakeLock = pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "TurboBrowser::BackgroundAudio")?.apply {
                    setReferenceCounted(false)
                    acquire(6 * 60 * 60 * 1000L) // Safe 6-hour max cap
                }
            }
        } catch (_: Exception) {
        }
        try {
            if (wifiLock?.isHeld != true) {
                val wm = applicationContext.getSystemService(WIFI_SERVICE) as? WifiManager
                @Suppress("DEPRECATION")
                val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    WifiManager.WIFI_MODE_FULL_LOW_LATENCY
                } else {
                    WifiManager.WIFI_MODE_FULL_HIGH_PERF
                }
                wifiLock = wm?.createWifiLock(mode, "TurboBrowser::BackgroundAudioWifi")?.apply {
                    setReferenceCounted(false)
                    acquire()
                }
            }
        } catch (_: Exception) {
        }
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Background Media Playback",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Keeps YouTube Music and audio playing when screen is off."
                setShowBadge(false)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
            val nm = getSystemService(NotificationManager::class.java)
            nm?.createNotificationChannel(channel)
        }
    }

    private fun actionPendingIntent(action: String, requestCode: Int): PendingIntent {
        val intent = Intent(this, BackgroundPlayService::class.java).apply { this.action = action }
        return PendingIntent.getService(
            this,
            requestCode,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
    }

    private fun buildNotification(): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (isMusicMode) putExtra(EXTRA_OPEN_MUSIC, true)
        }
        val openPending = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(if (isMusicMode) R.drawable.ic_youtube_music else R.drawable.ic_launcher_turbo)
            .setContentTitle(currentTitle)
            .setContentText(currentArtist)
            .setSubText(if (isMusicMode) "TurboBrowser Music" else null)
            .setOngoing(currentIsPlaying)
            .setOnlyAlertOnce(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(openPending)
            .setPriority(NotificationCompat.PRIORITY_LOW)

        if (isMusicMode) {
            builder
                .addAction(
                    android.R.drawable.ic_media_previous,
                    "Prev",
                    actionPendingIntent(ACTION_PREV, 11)
                )
                .addAction(
                    if (currentIsPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play,
                    if (currentIsPlaying) "Pause" else "Play",
                    actionPendingIntent(ACTION_TOGGLE, 12)
                )
                .addAction(
                    android.R.drawable.ic_media_next,
                    "Next",
                    actionPendingIntent(ACTION_NEXT, 13)
                )
                .addAction(
                    android.R.drawable.ic_menu_close_clear_cancel,
                    "Stop",
                    actionPendingIntent(ACTION_STOP, 14)
                )
        } else {
            builder.addAction(
                android.R.drawable.ic_media_pause,
                "Stop",
                actionPendingIntent(ACTION_STOP, 14)
            )
        }

        return builder.build()
    }

    override fun onDestroy() {
        try {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        } catch (_: Exception) {
        }
        try {
            if (wifiLock?.isHeld == true) wifiLock?.release()
        } catch (_: Exception) {
        }
        wakeLock = null
        wifiLock = null
        super.onDestroy()
    }

    companion object {
        const val CHANNEL_ID = "turbobrowser_bg_audio"
        const val NOTIFICATION_ID = 1042
        const val ACTION_PREV = "com.turbobrowser.app.ACTION_MEDIA_PREV"
        const val ACTION_TOGGLE = "com.turbobrowser.app.ACTION_MEDIA_TOGGLE"
        const val ACTION_NEXT = "com.turbobrowser.app.ACTION_MEDIA_NEXT"
        const val ACTION_STOP = "com.turbobrowser.app.ACTION_STOP_BG"

        const val EXTRA_TITLE = "extra_title"
        const val EXTRA_ARTIST = "extra_artist"
        const val EXTRA_IS_MUSIC = "extra_is_music"
        const val EXTRA_IS_PLAYING = "extra_is_playing"
        const val EXTRA_OPEN_MUSIC = "extra_open_music"

        @Volatile
        var mediaCommandListener: ((action: String) -> Unit)? = null

        fun startOrUpdateMusic(
            context: Context,
            title: String,
            artist: String,
            isPlaying: Boolean
        ) {
            try {
                val intent = Intent(context, BackgroundPlayService::class.java).apply {
                    putExtra(EXTRA_TITLE, title)
                    putExtra(EXTRA_ARTIST, artist)
                    putExtra(EXTRA_IS_MUSIC, true)
                    putExtra(EXTRA_IS_PLAYING, isPlaying)
                }
                ContextCompat.startForegroundService(context, intent)
            } catch (_: Exception) {
            }
        }
    }
}
