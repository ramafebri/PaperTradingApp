package org.trading.project.service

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
import android.util.Log
import androidx.core.app.NotificationCompat
import org.koin.android.ext.android.inject
import org.trading.project.MainActivity
import org.trading.project.R
import org.trading.project.session.BackgroundStreaming

class TradeStreamService : Service() {

    private val backgroundStreaming: BackgroundStreaming by inject()

    override fun onCreate() {
        super.onCreate()
        running = true
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stoppedByUser = true
            stopSelf()
            return START_NOT_STICKY
        }
        if (!startForegroundWithNotification()) {
            // The OS refused to promote us to a foreground service, for example when it
            // restarted the process in the background. Stop instead of crashing.
            stopSelf()
            return START_NOT_STICKY
        }
        backgroundStreaming.setEnabled(true)
        return START_STICKY
    }

    override fun onDestroy() {
        running = false
        backgroundStreaming.setEnabled(false)
        super.onDestroy()
    }

    private fun startForegroundWithNotification(): Boolean = try {
        ensureChannel()
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
        true
    } catch (error: IllegalStateException) {
        // ForegroundServiceStartNotAllowedException (Android 12+) and similar restrictions.
        Log.w(TAG, "Foreground streaming is not allowed right now", error)
        false
    } catch (error: SecurityException) {
        Log.w(TAG, "Missing foreground service permission", error)
        false
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.trade_stream_channel_name),
            NotificationManager.IMPORTANCE_LOW,
        )
        manager.createNotificationChannel(channel)
    }

    private fun buildNotification(): Notification {
        val openApp = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val stop = PendingIntent.getService(
            this,
            1,
            Intent(this, TradeStreamService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(getString(R.string.trade_stream_notification_title))
            .setContentText(getString(R.string.trade_stream_notification_text))
            .setContentIntent(openApp)
            .setOngoing(true)
            .addAction(0, getString(R.string.trade_stream_stop), stop)
            .build()
    }

    companion object {
        const val ACTION_STOP = "org.trading.project.service.action.STOP"
        private const val TAG = "TradeStreamService"
        private const val CHANNEL_ID = "trade_stream"
        private const val NOTIFICATION_ID = 1

        @Volatile
        private var running = false

        @Volatile
        private var stoppedByUser = false

        /**
         * Starts background streaming. Must be called while the app is in the foreground
         * (Android 12+ forbids starting a foreground service from the background), which is
         * why this is wired to [MainActivity.onStart] rather than Application.onCreate.
         */
        fun start(context: Context) {
            if (running || stoppedByUser) return
            running = true
            try {
                val intent = Intent(context, TradeStreamService::class.java)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            } catch (error: IllegalStateException) {
                // ForegroundServiceStartNotAllowedException (Android 12+) and similar
                // restrictions. Streaming stays foreground-only; never crash the app.
                running = false
            } catch (error: SecurityException) {
                running = false
            }
        }
    }
}
