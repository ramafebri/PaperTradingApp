package org.trading.project.integration

import kotlin.test.assertEquals
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlin.time.TimeMark
import kotlin.time.TimeSource
import org.trading.project.data.persistence.PaperTradingDatabase
import org.trading.project.domain.model.AmountUnit
import org.trading.project.domain.model.Candle
import org.trading.project.domain.model.Decimal
import org.trading.project.domain.model.OrderRequest
import org.trading.project.domain.model.OrderSide
import org.trading.project.domain.model.PriceSnapshot
import org.trading.project.domain.model.TradeTick
import org.trading.project.domain.model.Wallet
import org.trading.project.domain.port.WallClock

internal val TEST_NOW: Instant = Instant.fromEpochMilliseconds(1_700_000_000_000)

internal class MutableClock(var now: Instant = TEST_NOW) : WallClock {
    override fun now(): Instant = now
}

internal fun snapshot(
    price: String,
    sessionId: Long = 1L,
    tickId: Long = 1L,
    mark: TimeMark = TimeSource.Monotonic.markNow(),
): PriceSnapshot {
    val value = Decimal.parse(price)
    val candle = Candle(
        openTime = TEST_NOW,
        closeTime = TEST_NOW + 60.seconds,
        open = value,
        high = value,
        low = value,
        close = value,
        volume = Decimal.ONE,
    )
    return PriceSnapshot(
        price = value,
        sourceAt = TEST_NOW,
        receivedAt = TEST_NOW,
        freshnessMark = mark,
        sessionId = sessionId,
        tickId = tickId,
        candle = candle,
    )
}

internal fun staleMark(elapsed: Duration = 11.seconds): TimeMark = object : TimeMark {
    override fun elapsedNow(): Duration = elapsed
}

internal fun orderRequest(
    id: String,
    side: OrderSide,
    amount: String,
    unit: AmountUnit,
): OrderRequest = OrderRequest(id, side, Decimal.parse(amount), unit)

internal fun tradeTick(
    price: String,
    sessionId: Long = 1L,
    tradeId: Long = 1L,
    mark: TimeMark = TimeSource.Monotonic.markNow(),
    quantity: String = "0.00100000",
    isBuyerMaker: Boolean = false,
): TradeTick = TradeTick(
    price = Decimal.parse(price),
    quantity = Decimal.parse(quantity),
    eventAt = TEST_NOW,
    receivedAt = TEST_NOW,
    freshnessMark = mark,
    sessionId = sessionId,
    tradeId = tradeId,
    isBuyerMaker = isBuyerMaker,
)

internal fun assertWallet(
    db: PaperTradingDatabase,
    usd: String,
    btc: String,
    costBasis: String,
    realizedPnl: String,
    revision: Long,
) {
    val wallet: Wallet = db.walletQueries.selectWallet().executeAsOne().let {
        Wallet(
            usdBalance = it.usd_balance,
            btcBalance = it.btc_balance,
            remainingCostBasis = it.remaining_cost_basis,
            realizedPnl = it.realized_pnl,
            revision = it.revision,
            createdAt = Instant.fromEpochMilliseconds(it.created_at_epoch_ms),
            updatedAt = Instant.fromEpochMilliseconds(it.updated_at_epoch_ms),
        )
    }
    assertEquals(0, wallet.usdBalance.compareTo(Decimal.parse(usd)), "USD balance")
    assertEquals(0, wallet.btcBalance.compareTo(Decimal.parse(btc)), "BTC balance")
    assertEquals(0, wallet.remainingCostBasis.compareTo(Decimal.parse(costBasis)), "Cost basis")
    assertEquals(0, wallet.realizedPnl.compareTo(Decimal.parse(realizedPnl)), "Realized PnL")
    assertEquals(revision, wallet.revision, "Wallet revision")
}

internal fun tradeCount(db: PaperTradingDatabase): Int =
    db.walletQueries.newestLedgerPage(1_000).executeAsList().size

internal fun seedTrades(db: PaperTradingDatabase, count: Int) {
    repeat(count) { index ->
        val id = index + 1L
        db.walletQueries.insertTrade(
            local_order_id = "seed-$id",
            side = "BUY",
            execution_price = Decimal.parse("50000"),
            btc_quantity = Decimal.parse("0.001"),
            usd_amount = Decimal.parse("50"),
            price_source_at_epoch_ms = id,
            price_received_at_epoch_ms = id,
            recorded_at_epoch_ms = id,
        )
    }
}
