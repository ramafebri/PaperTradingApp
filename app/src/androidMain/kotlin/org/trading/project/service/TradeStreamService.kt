package org.trading.project.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.drawable.Icon
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.koin.android.ext.android.inject
import org.trading.project.MainActivity
import org.trading.project.PaperTradingApplication
import org.trading.project.R
import org.trading.project.session.BackgroundStreaming
import org.trading.project.session.TradingSessionStore

/**
 * Keeps the Binance agg-trade WebSocket and limit-order matching alive while the
 * app is not visible, and reports fills the user cannot see on screen.
 */
class TradeStreamService : Service() {

    private val backgroundStreaming: BackgroundStreaming by inject()
    private val app: PaperTradingApplication by inject()
    private val store: TradingSessionStore by inject()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private var fillJob: Job? = null

    override fun onCreate() {
        super.onCreate()
        gate.onServiceCreated()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            gate.onUserStopped()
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
        // Subscribe before the store starts streaming so a fill cannot slip through
        // between the socket opening and the notification collector.
        observeOrderFills()
        // start() is idempotent. Calling it here keeps streaming and matching alive when
        // the OS restarts the service after process death, with no UI to start the store.
        store.start()
        return START_STICKY
    }

    override fun onDestroy() {
        fillJob = null
        scope.cancel()
        gate.onServiceDestroyed()
        backgroundStreaming.setEnabled(false)
        super.onDestroy()
    }

    /**
     * Android 15+ caps dataSync foreground services. Stop cleanly; opening the app
     * starts streaming again.
     */
    override fun onTimeout(startId: Int) {
        backgroundStreaming.setEnabled(false)
        stopSelf(startId)
    }

    private fun observeOrderFills() {
        if (fillJob?.isActive == true) return
        fillJob = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            store.limitOrderFills.collect { trade ->
                if (!app.foreground.value) {
                    OrderFillNotification.post(this@TradeStreamService, trade, fillNotificationIds.incrementAndGet())
                }
            }
        }
    }

    private fun startForegroundWithNotification(): Boolean = try {
        ensureChannels()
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

    private fun ensureChannels() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                getString(R.string.trade_stream_channel_name),
                NotificationManager.IMPORTANCE_LOW,
            ),
        )
        manager.createNotificationChannel(
            NotificationChannel(
                OrderFillNotification.CHANNEL_ID,
                getString(R.string.order_fills_channel_name),
                NotificationManager.IMPORTANCE_DEFAULT,
            ),
        )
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
            .setSmallIcon(R.drawable.gemini)
            .setLargeIcon(Icon.createWithResource(this, R.drawable.gemini))
            .setContentTitle(getString(R.string.trade_stream_notification_title))
            .setContentText(getString(R.string.trade_stream_notification_text))
            .setContentIntent(openApp)
            .setOngoing(true)
            .setAutoCancel(false)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .addAction(0, getString(R.string.trade_stream_stop), stop)
            .build()
    }

    companion object {
        const val ACTION_STOP = "org.trading.project.service.action.STOP"
        private const val TAG = "TradeStreamService"
        private const val CHANNEL_ID = "trade_stream"
        private const val NOTIFICATION_ID = 1

        private val fillNotificationIds = AtomicInteger(1_000)

        internal val gate = ServiceStartGate()

        /**
         * Starts background streaming. Must be called while the app is in the foreground
         * (Android 12+ forbids starting a foreground service from the background), which is
         * why this is wired to [MainActivity.onStart] rather than Application.onCreate.
         *
         * Opening the app clears a previous user stop, so the service is always restored.
         */
        fun start(context: Context) {
            gate.onAppOpened()
            if (!gate.onStartRequested()) return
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
                Log.w(TAG, "Background streaming is not allowed right now", error)
                gate.onStartFailed()
            } catch (error: SecurityException) {
                Log.w(TAG, "Missing foreground service permission", error)
                gate.onStartFailed()
            }
        }
    }
}
