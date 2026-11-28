package org.trading.project.service

import android.app.Notification
import android.content.Context
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.Instant
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.trading.project.MainActivity
import org.trading.project.R
import org.trading.project.domain.model.Decimal
import org.trading.project.domain.model.OrderSide
import org.trading.project.domain.model.Trade

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class OrderFillNotificationTest {

    private val context: Context = RuntimeEnvironment.getApplication()

    @Test
    fun buyFillNotificationDescribesTheCommittedTrade() {
        val notification = OrderFillNotification.build(context, trade(OrderSide.BUY))

        assertEquals(OrderFillNotification.CHANNEL_ID, notification.channelId)
        assertTrue(notification.flags and Notification.FLAG_AUTO_CANCEL != 0)
        assertEquals(R.drawable.gemini, notification.smallIcon.resId)
        assertEquals(R.drawable.gemini, notification.getLargeIcon()?.resId)
        assertEquals("Buy limit order filled", title(notification))
        assertEquals("0.1 BTC @ \$50,000.00 · \$5,000.00", text(notification))
        val intent = notification.contentIntent?.let { pendingIntent ->
            org.robolectric.Shadows.shadowOf(pendingIntent).savedIntent
        }
        assertNotNull(intent)
        assertEquals(MainActivity::class.java.name, intent.component?.className)
    }

    @Test
    fun sellFillNotificationUsesTheSellTitle() {
        val notification = OrderFillNotification.build(context, trade(OrderSide.SELL))

        assertEquals("Sell limit order filled", title(notification))
        assertTrue(text(notification).contains("0.1 BTC"))
    }

    private fun trade(side: OrderSide) = Trade(
        ledgerId = 1,
        localOrderId = "order-1",
        side = side,
        executionPrice = Decimal.parse("50000"),
        btcQuantity = Decimal.parse("0.1"),
        usdAmount = Decimal.parse("5000"),
        priceSourceAt = Instant.fromEpochMilliseconds(1_000),
        priceReceivedAt = Instant.fromEpochMilliseconds(1_000),
        recordedAt = Instant.fromEpochMilliseconds(1_000),
    )

    private fun title(notification: Notification): String =
        notification.extras.getCharSequence(Notification.EXTRA_TITLE).toString()

    private fun text(notification: Notification): String =
        notification.extras.getCharSequence(Notification.EXTRA_TEXT).toString()
}
