package com.dglab.android.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.dglab.android.MainActivity

class PlaybackForegroundService : Service() {

    companion object {
        const val CHANNEL_ID = "dglab_playback_channel"
        const val NOTIF_ID = 1001
        const val ACTION_START = "com.dglab.android.ACTION_START"
        const val ACTION_START_PROJECTION = "com.dglab.android.ACTION_START_PROJECTION"
        const val ACTION_UPDATE = "com.dglab.android.ACTION_UPDATE"
        const val ACTION_STOP_ALL = "com.dglab.android.ACTION_STOP_ALL"
        const val EXTRA_STATUS = "extra_status"

        @Volatile
        var onEmergencyStopRequested: (() -> Unit)? = null

        @Volatile
        var onProjectionForegroundReady: (() -> Unit)? = null

        @Volatile
        var projectionActive: Boolean = false

        fun start(context: Context, status: String) {
            val intent = Intent(context, PlaybackForegroundService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_STATUS, status)
            }
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            }
        }

        fun startForMediaProjection(context: Context, status: String, onReady: () -> Unit) {
            onProjectionForegroundReady = onReady
            val intent = Intent(context, PlaybackForegroundService::class.java).apply {
                action = ACTION_START_PROJECTION
                putExtra(EXTRA_STATUS, status)
            }
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            }
        }

        fun update(context: Context, status: String) {
            val intent = Intent(context, PlaybackForegroundService::class.java).apply {
                action = ACTION_UPDATE
                putExtra(EXTRA_STATUS, status)
            }
            runCatching { context.startService(intent) }
        }

        fun stop(context: Context) {
            projectionActive = false
            runCatching { context.stopService(Intent(context, PlaybackForegroundService::class.java)) }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP_ALL -> {
                projectionActive = false
                onEmergencyStopRequested?.invoke()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
            ACTION_START_PROJECTION -> {
                val text = intent.getStringExtra(EXTRA_STATUS) ?: "กำลังซิงก์เสียงจากมือถือ"
                val notif = buildNotification(text)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val fgsType = ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE or
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
                    runCatching { startForeground(NOTIF_ID, notif, fgsType) }
                        .onFailure { _ ->
                            runCatching { startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION) }
                                .onFailure { startForeground(NOTIF_ID, notif) }
                        }
                } else {
                    startForeground(NOTIF_ID, notif)
                }
                projectionActive = true
                val cb = onProjectionForegroundReady
                onProjectionForegroundReady = null
                cb?.invoke()
            }
            ACTION_START -> {
                val text = intent.getStringExtra(EXTRA_STATUS) ?: "กำลังควบคุม COYOTE 3.0"
                val notif = buildNotification(text)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val fgsType = if (projectionActive) {
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE or ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
                    } else {
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
                    }
                    runCatching { startForeground(NOTIF_ID, notif, fgsType) }
                        .onFailure { startForeground(NOTIF_ID, notif) }
                } else {
                    startForeground(NOTIF_ID, notif)
                }
            }
            ACTION_UPDATE -> {
                val text = intent.getStringExtra(EXTRA_STATUS) ?: return START_NOT_STICKY
                val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                nm.notify(NOTIF_ID, buildNotification(text))
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        projectionActive = false
        super.onDestroy()
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel(
                CHANNEL_ID,
                "DG-LAB Playback & Audio Sync",
                NotificationManager.IMPORTANCE_LOW
            )
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(ch)
        }
    }

    private fun buildNotification(status: String): Notification {
        val openIntent = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopIntent = PendingIntent.getService(
            this, 1,
            Intent(this, PlaybackForegroundService::class.java).apply { action = ACTION_STOP_ALL },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
            .setContentTitle("DG-LAB TH กำลังทำงาน")
            .setContentText(status)
            .setOngoing(true)
            .setContentIntent(openIntent)
            .addAction(android.R.drawable.ic_media_pause, "■ หยุดฉุกเฉิน", stopIntent)
            .build()
    }
}
