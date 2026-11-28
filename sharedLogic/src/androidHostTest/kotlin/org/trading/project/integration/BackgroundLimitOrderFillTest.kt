package org.trading.project.integration

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import org.trading.project.domain.model.Decimal
import org.trading.project.domain.model.LimitOrderRequest
import org.trading.project.domain.model.OrderSide
import org.trading.project.domain.model.OrderType
import org.trading.project.domain.model.PriceAvailability
import org.trading.project.session.AppIntent

class BackgroundLimitOrderFillTest {

    @Test
    fun backgroundTradeTickFillsRestingLimitOrderAfterKlineSnapshotCleared() =
        sessionTest { harness, database ->
            harness.emitConnected(1)
            harness.emitTick("50000")
            awaitUntil("live price") { harness.state.value.priceAvailability == PriceAvailability.LIVE }

            harness.dispatch(AppIntent.SelectOrderType(OrderType.LIMIT))
            harness.dispatch(AppIntent.PriceChanged("50000"))
            harness.dispatch(AppIntent.AmountChanged("0.1"))
            harness.dispatch(AppIntent.SubmitOrder)
            awaitUntil("open order") { harness.state.value.openOrders.size == 1 }

            coroutineScope {
                val fill = async(start = CoroutineStart.UNDISPATCHED) {
                    harness.sessionStore.limitOrderFills.first()
                }

                harness.setForeground(false)
                awaitUntil("backgrounded") {
                    !harness.state.value.foreground && harness.state.value.latestPrice == null
                }
                awaitUntil("trade stream subscribed") { harness.tradeFeed.activeCollectors > 0 }

                harness.emitTradeTick("49000")

                val trade = fill.await()
                assertEquals("order-1", trade.localOrderId)
                assertEquals("50000", trade.executionPrice.toPlainString())
                assertEquals("0.1", trade.btcQuantity.toPlainString())
            }

            awaitUntil("order persisted as filled") {
                database.db.limitOrderQueries.selectByOrderId("order-1")
                    .executeAsOneOrNull()?.status == "FILLED"
            }
            assertTrue(harness.state.value.ledger.any { it.localOrderId == "order-1" })
        }

    @Test
    fun coldBackgroundSessionFillsAnOpenOrder() = sessionTest(foreground = false) { harness, database ->
        val placed = harness.limitOrderManager.place(
            LimitOrderRequest(
                localOrderId = "cold-order",
                side = OrderSide.BUY,
                limitPrice = Decimal.parse("45000"),
                quantity = Decimal.parse("0.1"),
            ),
        ).getOrThrow()
        assertEquals("cold-order", placed.localOrderId)

        awaitUntil("trade stream subscribed") { harness.tradeFeed.activeCollectors > 0 }

        harness.emitTradeTick("44000")

        awaitUntil("cold order filled") {
            database.db.limitOrderQueries.selectByOrderId("cold-order")
                .executeAsOneOrNull()?.status == "FILLED"
        }
    }
}
