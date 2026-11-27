package org.trading.project.domain.math

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Instant
import org.trading.project.domain.model.Decimal
import org.trading.project.domain.model.OrderSide
import org.trading.project.domain.model.Trade

class TradeStatisticsTest {

    private val yearStart: Instant = Instant.parse("2026-01-01T00:00:00Z")

    @Test
    fun emptyLedgerYieldsZeroedStats() {
        val stats = TradeStatistics.yearToDate(emptyList(), yearStart)
        assertEquals(0, stats.totalOrders)
        assertEquals(Decimal.ZERO, stats.totalVolumeUsd)
        assertEquals(0, stats.closedTrades)
        assertNull(stats.winRatePercent)
    }

    @Test
    fun buysWithoutSellsLeaveWinRateUndefined() {
        val stats = TradeStatistics.yearToDate(
            listOf(
                trade(1, OrderSide.BUY, btc = "0.5", usd = "25000"),
                trade(2, OrderSide.BUY, btc = "0.5", usd = "30000"),
            ),
            yearStart,
        )
        assertEquals(2, stats.totalOrders)
        assertEquals(Decimal.parse("55000"), stats.totalVolumeUsd)
        assertEquals(0, stats.closedTrades)
        assertNull(stats.winRatePercent)
    }

    @Test
    fun sellsAreClassifiedAsWinsAndLosses() {
        val stats = TradeStatistics.yearToDate(
            listOf(
                trade(1, OrderSide.BUY, btc = "1", usd = "50000"),
                trade(2, OrderSide.SELL, btc = "0.5", usd = "30000"),
                trade(3, OrderSide.SELL, btc = "0.5", usd = "20000"),
            ),
            yearStart,
        )
        assertEquals(3, stats.totalOrders)
        assertEquals(Decimal.parse("100000"), stats.totalVolumeUsd)
        assertEquals(1, stats.wins)
        assertEquals(1, stats.losses)
        assertEquals(2, stats.closedTrades)
        assertEquals(0, Decimal.parse("50").compareTo(stats.winRatePercent!!))
    }

    @Test
    fun breakevenSellCountsAsLoss() {
        val stats = TradeStatistics.yearToDate(
            listOf(
                trade(1, OrderSide.BUY, btc = "1", usd = "50000"),
                trade(2, OrderSide.SELL, btc = "1", usd = "50000"),
            ),
            yearStart,
        )
        assertEquals(0, stats.wins)
        assertEquals(1, stats.losses)
    }

    @Test
    fun preYearTradesEstablishCostBasisButAreNotCounted() {
        val stats = TradeStatistics.yearToDate(
            listOf(
                trade(1, OrderSide.BUY, btc = "1", usd = "50000", recordedAt = Instant.parse("2025-12-15T00:00:00Z")),
                trade(2, OrderSide.SELL, btc = "1", usd = "60000", recordedAt = Instant.parse("2026-01-10T00:00:00Z")),
            ),
            yearStart,
        )
        assertEquals(1, stats.totalOrders)
        assertEquals(Decimal.parse("60000"), stats.totalVolumeUsd)
        assertEquals(1, stats.wins)
        assertEquals(0, stats.losses)
        assertEquals(0, Decimal.parse("100").compareTo(stats.winRatePercent!!))
    }

    @Test
    fun preYearSellIsNotCountedAsClosedTrade() {
        val stats = TradeStatistics.yearToDate(
            listOf(
                trade(1, OrderSide.BUY, btc = "1", usd = "50000", recordedAt = Instant.parse("2025-12-15T00:00:00Z")),
                trade(2, OrderSide.SELL, btc = "1", usd = "60000", recordedAt = Instant.parse("2025-12-20T00:00:00Z")),
            ),
            yearStart,
        )
        assertEquals(0, stats.totalOrders)
        assertEquals(0, stats.closedTrades)
        assertNull(stats.winRatePercent)
    }

    @Test
    fun winRateRoundsToTwoDecimals() {
        val buys = listOf(trade(1, OrderSide.BUY, btc = "22", usd = "22000"))
        val sells = (0 until 22).map { index ->
            val winning = index < 9
            trade(
                ledgerId = index + 2L,
                side = OrderSide.SELL,
                btc = "1",
                usd = if (winning) "1100" else "900",
                recordedAt = yearStart,
            )
        }
        val stats = TradeStatistics.yearToDate(buys + sells, yearStart)
        assertEquals(22, stats.closedTrades)
        assertEquals(9, stats.wins)
        assertEquals(13, stats.losses)
        assertEquals("40.91", stats.winRatePercent?.toPlainString())
    }

    private fun trade(
        ledgerId: Long,
        side: OrderSide,
        btc: String,
        usd: String,
        recordedAt: Instant = yearStart,
    ): Trade = Trade(
        ledgerId = ledgerId,
        localOrderId = "order-$ledgerId",
        side = side,
        executionPrice = Decimal.parse("50000"),
        btcQuantity = Decimal.parse(btc),
        usdAmount = Decimal.parse(usd),
        priceSourceAt = recordedAt,
        priceReceivedAt = recordedAt,
        recordedAt = recordedAt,
    )
}
