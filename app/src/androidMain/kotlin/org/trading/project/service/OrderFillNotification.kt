package org.trading.project.service

import android.Manifest
import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Icon
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import org.trading.project.MainActivity
import org.trading.project.R
import org.trading.project.domain.math.TradeMath
import org.trading.project.domain.model.OrderSide
import org.trading.project.domain.model.Trade

/** Builds and posts the notification shown when a limit order fills off screen. */
internal object OrderFillNotification {

    const val CHANNEL_ID = "order_fills"

    fun post(context: Context, trade: Trade, notificationId: Int) {
        if (!canPostNotifications(context)) return
        NotificationManagerCompat.from(context).notify(notificationId, build(context, trade))
    }

    fun build(context: Context, trade: Trade): Notification {
        val openApp = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.gemini)
            .setLargeIcon(Icon.createWithResource(context, R.drawable.gemini))
            .setContentTitle(context.getString(titleFor(trade.side)))
            .setContentText(
                context.getString(
                    R.string.order_fill_text,
                    displayQuantity(trade),
                    TradeMath.displayUsdAmount(trade.executionPrice),
                    TradeMath.displayUsdAmount(trade.usdAmount),
                ),
            )
            .setContentIntent(openApp)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
    }

    private fun canPostNotifications(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return false
        }
        return NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    private fun displayQuantity(trade: Trade): String {
        val display = TradeMath.displayBtc(trade.btcQuantity)
        if (!display.contains('.')) return display
        return display.trimEnd('0').trimEnd('.')
    }

    private fun titleFor(side: OrderSide): Int = when (side) {
        OrderSide.BUY -> R.string.order_fill_buy_title
        OrderSide.SELL -> R.string.order_fill_sell_title
    }
}
