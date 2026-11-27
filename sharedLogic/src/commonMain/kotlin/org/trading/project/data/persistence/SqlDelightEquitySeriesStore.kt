package org.trading.project.data.persistence

import kotlin.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.trading.project.domain.model.CashFlowKind
import org.trading.project.domain.model.Decimal
import org.trading.project.domain.model.EquityPoint
import org.trading.project.domain.model.Interval
import org.trading.project.domain.model.TRADING_SYMBOL
import org.trading.project.domain.port.EquitySeriesStore

/**
 * Derives the account-value curve from the append-only ledger:
 *
 * `balances(t) = series_start + trades + deposits/withdrawals up to t`
 * `equity(t)   = usd(t) + btc(t) x close(day)`
 *
 * Daily points are persisted, keyed by the candle close time, so rebuilding is
 * idempotent. The series-start point is persisted once and gives the chart a
 * baseline on the first day.
 */
class SqlDelightEquitySeriesStore(
    private val database: PaperTradingDatabase,
) : EquitySeriesStore {
    private val walletQueries = database.walletQueries
    private val cashFlowQueries = database.cashFlowQueries
    private val candleQueries = database.candleQueries
    private val equityPointQueries = database.equityPointQueries

    override suspend fun rebuild(now: Instant, livePrice: Decimal?): Boolean = withContext(Dispatchers.Default) {
        val start = cashFlowQueries.selectSeriesStart().executeAsOneOrNull() ?: return@withContext false
        val startAtMs = start.occurred_at_epoch_ms
        val startUsd = start.usd_amount
        val startBtc = start.btc_amount

        val existingStartPoint = equityPointQueries.selectEquityPointAt(startAtMs).executeAsOneOrNull()
        if (existingStartPoint == null && livePrice != null) {
            equityPointQueries.upsertEquityPoint(
                at_epoch_ms = startAtMs,
                total_equity = startUsd + startBtc * livePrice,
                usd_total = startUsd,
                btc_total = startBtc,
                mark_price = livePrice,
            )
        }
        val hasStartPoint = existingStartPoint != null || livePrice != null

        val events = ledgerEventsAfter(startAtMs)
        val candles = candleQueries.selectCandles(TRADING_SYMBOL, Interval.ONE_DAY.code)
            .executeAsList()
            .filter { it.close_time_epoch_ms in (startAtMs + 1)..now.toEpochMilliseconds() }

        if (candles.isNotEmpty()) {
            var usd = startUsd
            var btc = startBtc
            var eventIndex = 0
            database.transaction {
                for (candle in candles) {
                    val closeAtMs = candle.close_time_epoch_ms
                    while (eventIndex < events.size && events[eventIndex].atMs <= closeAtMs) {
                        val event = events[eventIndex]
                        usd += event.usdDelta
                        btc += event.btcDelta
                        eventIndex++
                    }
                    equityPointQueries.upsertEquityPoint(
                        at_epoch_ms = closeAtMs,
                        total_equity = usd + btc * candle.close_price,
                        usd_total = usd,
                        btc_total = btc,
                        mark_price = candle.close_price,
                    )
                }
            }
        }

        hasStartPoint
    }

    override suspend fun series(since: Instant): List<EquityPoint> = withContext(Dispatchers.Default) {
        equityPointQueries.selectEquityPointsSince(since.toEpochMilliseconds())
            .executeAsList()
            .map { EquityPoint(Instant.fromEpochMilliseconds(it.at_epoch_ms), it.total_equity) }
    }

    private fun ledgerEventsAfter(startAtMs: Long): List<LedgerEvent> {
        val events = mutableListOf<LedgerEvent>()
        for (trade in walletQueries.allTradesAscending().executeAsList()) {
            if (trade.recorded_at_epoch_ms <= startAtMs) continue
            val isBuy = trade.side == "BUY"
            events += LedgerEvent(
                atMs = trade.recorded_at_epoch_ms,
                usdDelta = if (isBuy) trade.usd_amount.unaryMinus() else trade.usd_amount,
                btcDelta = if (isBuy) trade.btc_quantity else trade.btc_quantity.unaryMinus(),
            )
        }
        for (flow in cashFlowQueries.selectCashFlows().executeAsList()) {
            if (flow.occurred_at_epoch_ms <= startAtMs) continue
            if (flow.kind == CashFlowKind.SERIES_START.name) continue
            val sign = if (flow.kind == CashFlowKind.WITHDRAWAL.name) Decimal.ONE.unaryMinus() else Decimal.ONE
            events += LedgerEvent(
                atMs = flow.occurred_at_epoch_ms,
                usdDelta = flow.usd_amount * sign,
                btcDelta = flow.btc_amount,
            )
        }
        return events.sortedBy { it.atMs }
    }

    private data class LedgerEvent(
        val atMs: Long,
        val usdDelta: Decimal,
        val btcDelta: Decimal,
    )
}
