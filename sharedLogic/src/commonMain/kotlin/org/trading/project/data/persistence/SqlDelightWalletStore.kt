package org.trading.project.data.persistence

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import app.cash.sqldelight.coroutines.mapToOneOrNull
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlin.time.Instant
import org.trading.project.domain.math.WalletTransition
import org.trading.project.domain.model.CashFlowKind
import org.trading.project.domain.model.Decimal
import org.trading.project.domain.model.LedgerPage
import org.trading.project.domain.model.LimitOrder
import org.trading.project.domain.model.LimitOrderStatus
import org.trading.project.domain.model.Trade
import org.trading.project.domain.model.TradeTick
import org.trading.project.domain.model.TradeTransition
import org.trading.project.domain.model.Wallet
import org.trading.project.domain.port.WalletStore

class SqlDelightWalletStore(
    private val database: PaperTradingDatabase,
) : WalletStore {
    private val queries = database.walletQueries

    override suspend fun initialize(now: Instant): Wallet = withContext(Dispatchers.Default) {
        database.transactionWithResult {
            queries.initialize(now.toEpochMilliseconds())
            val wallet = requireNotNull(queries.selectWallet().executeAsOneOrNull()).toDomain()
            val normalized = normalizeReservations(wallet, now)
            ensureSeriesStart(normalized, now)
            normalized
        }
    }

    /**
     * Upgrading from the pre-reservation schema: open limit orders had already
     * been deducted from the available balances. Move those amounts into the
     * reserved columns so total balances (and equity) include them again.
     */
    private fun normalizeReservations(wallet: Wallet, now: Instant): Wallet {
        if (!wallet.reservedUsd.isZero() || !wallet.reservedBtc.isZero()) return wallet
        val open = database.limitOrderQueries.selectOpenOrders().executeAsList()
        if (open.isEmpty()) return wallet
        val reservedUsd = open.filter { it.side == "BUY" }
            .fold(Decimal.ZERO) { total, order -> total + order.usd_value }
        val reservedBtc = open.filter { it.side == "SELL" }
            .fold(Decimal.ZERO) { total, order -> total + order.quantity }
        val reservedCostBasis = open.filter { it.side == "SELL" }
            .fold(Decimal.ZERO) { total, order -> total + order.reserved_cost_basis }
        val updated = wallet.copy(
            reservedUsd = reservedUsd,
            reservedBtc = reservedBtc,
            reservedCostBasis = reservedCostBasis,
        )
        val updatedRows = queries.updateWallet(
            usdBalance = updated.usdBalance,
            btcBalance = updated.btcBalance,
            remainingCostBasis = updated.remainingCostBasis,
            realizedPnl = updated.realizedPnl,
            reservedUsd = updated.reservedUsd,
            reservedBtc = updated.reservedBtc,
            reservedCostBasis = updated.reservedCostBasis,
            updatedAtEpochMs = now.toEpochMilliseconds(),
            expectedRevision = wallet.revision,
        ).value
        check(updatedRows == 1L) { "Wallet changed concurrently" }
        return updated.copy(revision = wallet.revision + 1, updatedAt = now)
    }

    /**
     * Writes the replay baseline once. The series starts from the current total
     * balances (including funds held by open limit orders) so a later rebuild
     * does not need events from before the app was upgraded.
     */
    private fun ensureSeriesStart(wallet: Wallet, now: Instant) {
        if (database.cashFlowQueries.selectSeriesStart().executeAsOneOrNull() != null) return
        database.cashFlowQueries.insertCashFlow(
            kind = CashFlowKind.SERIES_START.name,
            usd_amount = wallet.totalUsd,
            btc_amount = wallet.totalBtc,
            occurred_at_epoch_ms = now.toEpochMilliseconds(),
            idempotency_key = SERIES_START_KEY,
        )
    }

    override fun observeWallet(): Flow<Wallet?> = queries.selectWallet()
        .asFlow()
        .mapToOneOrNull(Dispatchers.Default)
        .map { it?.toDomain() }

    override suspend fun wallet(): Wallet? = withContext(Dispatchers.Default) {
        queries.selectWallet().executeAsOneOrNull()?.toDomain()
    }

    override suspend fun commit(transition: TradeTransition): Trade = withContext(Dispatchers.Default) {
        database.transactionWithResult {
            queries.selectTradeByOrderId(transition.request.localOrderId)
                .executeAsOneOrNull()?.let { return@transactionWithResult it.toDomain() }
            val trade = transition.trade
            val wallet = transition.updatedWallet
            queries.insertTrade(
                local_order_id = trade.localOrderId,
                side = trade.side.name,
                execution_price = trade.executionPrice,
                btc_quantity = trade.btcQuantity,
                usd_amount = trade.usdAmount,
                price_source_at_epoch_ms = trade.priceSourceAt.toEpochMilliseconds(),
                price_received_at_epoch_ms = trade.priceReceivedAt.toEpochMilliseconds(),
                recorded_at_epoch_ms = trade.recordedAt.toEpochMilliseconds(),
            )
            val updatedRows = queries.updateWallet(
                usdBalance = wallet.usdBalance,
                btcBalance = wallet.btcBalance,
                remainingCostBasis = wallet.remainingCostBasis,
                realizedPnl = wallet.realizedPnl,
                reservedUsd = wallet.reservedUsd,
                reservedBtc = wallet.reservedBtc,
                reservedCostBasis = wallet.reservedCostBasis,
                updatedAtEpochMs = wallet.updatedAt.toEpochMilliseconds(),
                expectedRevision = transition.expectedRevision,
            ).value
            check(updatedRows == 1L) {
                "Wallet changed concurrently"
            }
            requireNotNull(queries.selectTradeByOrderId(trade.localOrderId).executeAsOneOrNull()).toDomain()
        }
    }

    override suspend fun topUpUsd(amount: Decimal, now: Instant, idempotencyKey: String): Wallet = withContext(Dispatchers.Default) {
        require(amount.isPositive()) { "Top-up amount must be positive" }
        database.transactionWithResult {
            val wallet = requireNotNull(queries.selectWallet().executeAsOneOrNull()).toDomain()
            if (database.cashFlowQueries.selectCashFlowByKey(idempotencyKey).executeAsOneOrNull() != null) {
                return@transactionWithResult wallet
            }
            val updatedRows = queries.updateWallet(
                usdBalance = wallet.usdBalance + amount,
                btcBalance = wallet.btcBalance,
                remainingCostBasis = wallet.remainingCostBasis,
                realizedPnl = wallet.realizedPnl,
                reservedUsd = wallet.reservedUsd,
                reservedBtc = wallet.reservedBtc,
                reservedCostBasis = wallet.reservedCostBasis,
                updatedAtEpochMs = now.toEpochMilliseconds(),
                expectedRevision = wallet.revision,
            ).value
            check(updatedRows == 1L) {
                "Wallet changed concurrently"
            }
            database.cashFlowQueries.insertCashFlow(
                kind = CashFlowKind.DEPOSIT.name,
                usd_amount = amount,
                btc_amount = Decimal.ZERO,
                occurred_at_epoch_ms = now.toEpochMilliseconds(),
                idempotency_key = idempotencyKey,
            )
            requireNotNull(queries.selectWallet().executeAsOneOrNull()).toDomain()
        }
    }

    override suspend fun withdrawUsd(amount: Decimal, now: Instant, idempotencyKey: String): Wallet = withContext(Dispatchers.Default) {
        require(amount.isPositive()) { "Withdrawal amount must be positive" }
        database.transactionWithResult {
            val wallet = requireNotNull(queries.selectWallet().executeAsOneOrNull()).toDomain()
            if (database.cashFlowQueries.selectCashFlowByKey(idempotencyKey).executeAsOneOrNull() != null) {
                return@transactionWithResult wallet
            }
            require(amount <= wallet.usdBalance) { "Insufficient USD balance" }
            val updatedRows = queries.updateWallet(
                usdBalance = wallet.usdBalance - amount,
                btcBalance = wallet.btcBalance,
                remainingCostBasis = wallet.remainingCostBasis,
                realizedPnl = wallet.realizedPnl,
                reservedUsd = wallet.reservedUsd,
                reservedBtc = wallet.reservedBtc,
                reservedCostBasis = wallet.reservedCostBasis,
                updatedAtEpochMs = now.toEpochMilliseconds(),
                expectedRevision = wallet.revision,
            ).value
            check(updatedRows == 1L) {
                "Wallet changed concurrently"
            }
            database.cashFlowQueries.insertCashFlow(
                kind = CashFlowKind.WITHDRAWAL.name,
                usd_amount = amount,
                btc_amount = Decimal.ZERO,
                occurred_at_epoch_ms = now.toEpochMilliseconds(),
                idempotency_key = idempotencyKey,
            )
            requireNotNull(queries.selectWallet().executeAsOneOrNull()).toDomain()
        }
    }

    override suspend fun ledgerPage(beforeLedgerId: Long?, limit: Int): LedgerPage = withContext(Dispatchers.Default) {
        require(limit > 0)
        val rows = if (beforeLedgerId == null) {
            queries.newestLedgerPage(limit.toLong()).executeAsList()
        } else {
            queries.olderLedgerPage(beforeLedgerId, limit.toLong()).executeAsList()
        }
        val nextBeforeLedgerId = if (rows.size == limit) rows.lastOrNull()?.ledger_id else null
        LedgerPage(rows.map { it.toDomain() }, nextBeforeLedgerId)
    }

    override fun observeTrades(): Flow<List<Trade>> = queries.allTradesAscending()
        .asFlow()
        .mapToList(Dispatchers.Default)
        .map { rows -> rows.map { it.toDomain() } }

    override suspend fun reserveLimitOrder(order: LimitOrder, now: Instant): Wallet = withContext(Dispatchers.Default) {
        database.transactionWithResult {
            val wallet = requireNotNull(queries.selectWallet().executeAsOneOrNull()).toDomain()
            val updated = WalletTransition.reserve(wallet, order, now)
            applyWalletUpdate(wallet, updated, now)
            database.limitOrderQueries.insertOrder(
                local_order_id = order.localOrderId,
                side = order.side.name,
                limit_price = order.limitPrice,
                quantity = order.quantity,
                usd_value = order.usdValue,
                reserved_cost_basis = order.reservedCostBasis,
                filled_quantity = order.filledQuantity,
                status = order.status.name,
                created_at_epoch_ms = order.createdAt.toEpochMilliseconds(),
                updated_at_epoch_ms = order.updatedAt.toEpochMilliseconds(),
            )
            requireNotNull(queries.selectWallet().executeAsOneOrNull()).toDomain()
        }
    }

    override suspend fun settleLimitOrderFill(order: LimitOrder, tick: TradeTick, now: Instant): Trade = withContext(Dispatchers.Default) {
        database.transactionWithResult {
            val wallet = requireNotNull(queries.selectWallet().executeAsOneOrNull()).toDomain()
            val updated = WalletTransition.settleFill(wallet, order, now)
            applyWalletUpdate(wallet, updated, now)
            queries.insertTrade(
                local_order_id = order.localOrderId,
                side = order.side.name,
                execution_price = order.limitPrice,
                btc_quantity = order.quantity,
                usd_amount = order.usdValue,
                price_source_at_epoch_ms = tick.eventAt.toEpochMilliseconds(),
                price_received_at_epoch_ms = tick.receivedAt.toEpochMilliseconds(),
                recorded_at_epoch_ms = now.toEpochMilliseconds(),
            )
            database.limitOrderQueries.updateStatus(
                status = LimitOrderStatus.FILLED.name,
                filledQuantity = order.quantity,
                updatedAtEpochMs = now.toEpochMilliseconds(),
                localOrderId = order.localOrderId,
            )
            requireNotNull(queries.selectTradeByOrderId(order.localOrderId).executeAsOneOrNull()).toDomain()
        }
    }

    override suspend fun releaseLimitOrder(order: LimitOrder, now: Instant): Wallet = withContext(Dispatchers.Default) {
        database.transactionWithResult {
            val wallet = requireNotNull(queries.selectWallet().executeAsOneOrNull()).toDomain()
            val updated = WalletTransition.release(wallet, order, now)
            applyWalletUpdate(wallet, updated, now)
            database.limitOrderQueries.updateStatus(
                status = LimitOrderStatus.CANCELLED.name,
                filledQuantity = order.filledQuantity,
                updatedAtEpochMs = now.toEpochMilliseconds(),
                localOrderId = order.localOrderId,
            )
            requireNotNull(queries.selectWallet().executeAsOneOrNull()).toDomain()
        }
    }

    private fun applyWalletUpdate(current: Wallet, updated: Wallet, now: Instant) {
        val updatedRows = queries.updateWallet(
            usdBalance = updated.usdBalance,
            btcBalance = updated.btcBalance,
            remainingCostBasis = updated.remainingCostBasis,
            realizedPnl = updated.realizedPnl,
            reservedUsd = updated.reservedUsd,
            reservedBtc = updated.reservedBtc,
            reservedCostBasis = updated.reservedCostBasis,
            updatedAtEpochMs = now.toEpochMilliseconds(),
            expectedRevision = current.revision,
        ).value
        check(updatedRows == 1L) {
            "Wallet changed concurrently"
        }
    }

    private companion object {
        const val SERIES_START_KEY = "series-start"
    }
}
