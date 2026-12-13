package com.sshterm.ssh

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.sshterm.MainActivity

/**
 * Keeps SSH sessions alive while the app is in the background.
 *
 * Two things used to go wrong without this service:
 *  - Android froze the process, so the reader thread and the SSH keepalive timer
 *    stopped running; the carrier NAT then dropped the idle socket and the
 *    terminal was dead on return.
 *  - Even when the socket survived, the session was throttled into silence.
 *
 * A foreground service plus a partial wake lock keeps the CPU and the keepalive
 * timer running, so the connection stays open across screen-off and app
 * switching. It is started when a session opens and stopped when the last one
 * closes.
 */
class SessionKeepAliveService : Service() {

    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        running = true
        createChannel()
        ServiceCompat.startForeground(this, NOTIF_ID, buildNotification(), foregroundType())
        acquireWakeLock()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Refresh the text so it matches the current session count.
        notifyCount()
        return START_STICKY
    }

    /** Re-render the notification (the service keeps ownership of it). */
    private fun notifyCount() {
        runCatching {
            NotificationManagerCompat.from(this).notify(NOTIF_ID, buildNotification())
        }
    }

    override fun onDestroy() {
        running = false
        releaseWakeLock()
        super.onDestroy()
    }

    private fun foregroundType(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
        } else {
            0
        }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "SSH sessions",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "Keeps SSH connections alive in the background"
            setShowBadge(false)
        }
        getSystemService(NotificationManager::class.java)?.createNotificationChannel(channel)
    }

    private fun buildNotification() =
        NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(title())
            .setContentText(text())
            .setSmallIcon(android.R.drawable.stat_notify_sync)
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(openAppIntent())
            .build()

    private fun title(): String {
        val connected = SessionsManager.active.count { it.isConnected }
        return when {
            connected > 0 -> "SSH connected · $connected"
            SessionsManager.active.isNotEmpty() -> "SSH session open"
            else -> "SSH session"
        }
    }

    private fun text(): String {
        val connected = SessionsManager.active.count { it.isConnected }
        val total = SessionsManager.active.size
        return if (connected == total && total > 0) {
            "Keeping the connection and SSH keepalive alive in the background"
        } else {
            "$connected of $total session(s) connected"
        }
    }

    private fun openAppIntent(): PendingIntent {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        return PendingIntent.getActivity(
            this,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun acquireWakeLock() {
        if (wakeLock != null) return
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "sshterm:sessions").apply {
            setReferenceCounted(false)
            runCatching { acquire() }
        }
    }

    private fun releaseWakeLock() {
        wakeLock?.let { runCatching { if (it.isHeld) it.release() } }
        wakeLock = null
    }

    companion object {
        private const val CHANNEL_ID = "sshterm-sessions"
        private const val NOTIF_ID = 41

        @Volatile
        private var running = false

        /** Idempotent: safe to call on every connect. */
        fun start(context: Context?) {
            val ctx = context ?: return
            if (running) {
                refresh(ctx)
                return
            }
            runCatching {
                ContextCompat.startForegroundService(
                    ctx,
                    Intent(ctx, SessionKeepAliveService::class.java),
                )
            }
        }

        /** Re-render the notification text after a session connects/disconnects. */
        fun refresh(context: Context?) {
            val ctx = context ?: return
            if (!running) return
            // The service is already foregrounded, so this is not a background
            // service start; onStartCommand re-renders the notification.
            runCatching { ctx.startService(Intent(ctx, SessionKeepAliveService::class.java)) }
        }

        /** Stop the service once no sessions are left. */
        fun stop(context: Context?) {
            val ctx = context ?: return
            runCatching { ctx.stopService(Intent(ctx, SessionKeepAliveService::class.java)) }
        }
    }
}
