package org.trading.project.domain.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.time.Instant
import kotlin.time.TimeSource

class TradeTickTest {

    @Test
    fun quoteAmountIsPriceTimesQuantity() {
        val tick = tradeTick(price = "57945.86", quantity = "0.00400000")

        assertEquals(0, Decimal.parse("231.78344").compareTo(tick.quoteAmount), "Quote amount")
    }

    @Test
    fun takerIsTheBuyerUnlessTheBuyerRestedOnTheBook() {
        assertEquals(OrderSide.BUY, tradeTick(price = "57945.86", isBuyerMaker = false).takerSide)
        assertEquals(OrderSide.SELL, tradeTick(price = "57945.86", isBuyerMaker = true).takerSide)
    }

    @Test
    fun rejectsNonPositiveQuantity() {
        assertFailsWith<IllegalArgumentException> { tradeTick(price = "57945.86", quantity = "0") }
        assertFailsWith<IllegalArgumentException> { tradeTick(price = "57945.86", quantity = "-0.5") }
    }

    private fun tradeTick(
        price: String,
        quantity: String = "0.00100000",
        isBuyerMaker: Boolean = false,
    ): TradeTick = TradeTick(
        price = Decimal.parse(price),
        quantity = Decimal.parse(quantity),
        eventAt = Instant.fromEpochMilliseconds(1_700_000_000_000),
        receivedAt = Instant.fromEpochMilliseconds(1_700_000_000_000),
        freshnessMark = TimeSource.Monotonic.markNow(),
        sessionId = 1L,
        tradeId = 1L,
        isBuyerMaker = isBuyerMaker,
    )
}
