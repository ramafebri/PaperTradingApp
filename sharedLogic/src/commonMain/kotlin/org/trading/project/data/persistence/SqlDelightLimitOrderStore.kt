package org.trading.project.data.persistence

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlin.time.Instant
import org.trading.project.domain.model.Decimal
import org.trading.project.domain.model.LimitOrder
import org.trading.project.domain.model.LimitOrderStatus
import org.trading.project.domain.port.LimitOrderStore

class SqlDelightLimitOrderStore(
    private val database: PaperTradingDatabase,
) : LimitOrderStore {
    private val queries = database.limitOrderQueries

    override suspend fun insert(order: LimitOrder) {
        withContext(Dispatchers.Default) {
            queries.insertOrder(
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
        }
    }

    override fun observeOpenOrders(): Flow<List<LimitOrder>> = queries.selectOpenOrders()
        .asFlow()
        .mapToList(Dispatchers.Default)
        .map { rows -> rows.map { it.toDomain() } }

    override suspend fun openOrders(): List<LimitOrder> = withContext(Dispatchers.Default) {
        queries.selectOpenOrders().executeAsList().map { it.toDomain() }
    }

    override suspend fun byOrderId(localOrderId: String): LimitOrder? = withContext(Dispatchers.Default) {
        queries.selectByOrderId(localOrderId).executeAsOneOrNull()?.toDomain()
    }

    override suspend fun updateStatus(
        localOrderId: String,
        status: LimitOrderStatus,
        filledQuantity: Decimal,
        now: Instant,
    ): Boolean = withContext(Dispatchers.Default) {
        val updated = queries.updateStatus(
            status = status.name,
            filledQuantity = filledQuantity,
            updatedAtEpochMs = now.toEpochMilliseconds(),
            localOrderId = localOrderId,
        )
        updated.value > 0
    }
}
