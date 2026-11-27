package org.trading.project.integration

import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import java.io.File
import java.nio.file.Files
import java.util.Properties
import kotlin.time.Instant
import org.trading.project.data.persistence.PaperTradingDatabase
import org.trading.project.data.persistence.SqlDelightCandleCacheStore
import org.trading.project.data.persistence.SqlDelightWalletStore
import org.trading.project.data.persistence.createDatabase
import org.trading.project.domain.model.LimitOrder
import org.trading.project.domain.model.LimitOrderStatus
import org.trading.project.domain.model.OrderSide
import org.trading.project.domain.model.Decimal
import org.trading.project.domain.model.Wallet

/**
 * A real SQLDelight database backed by the JVM SQLite driver. Every integration
 * test uses this; production stores are never replaced with fakes.
 */
class TestDatabase private constructor(
    val driver: SqlDriver,
    val db: PaperTradingDatabase,
) : AutoCloseable {

    val walletStore: SqlDelightWalletStore = SqlDelightWalletStore(db)
    val candleStore: SqlDelightCandleCacheStore = SqlDelightCandleCacheStore(db)

    override fun close() {
        driver.close()
    }

    companion object {
        fun memory(): TestDatabase {
            val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY, Properties())
            PaperTradingDatabase.Schema.create(driver).value
            return wrap(driver)
        }

        fun tempFile(): File = Files.createTempFile("paper-trading-integration", ".db").toFile()

        fun deleteTemp(file: File) {
            file.delete()
            File("${file.absolutePath}-wal").delete()
            File("${file.absolutePath}-shm").delete()
        }

        fun newDriver(file: File): SqlDriver =
            JdbcSqliteDriver("jdbc:sqlite:${file.absolutePath}", Properties()).also { driver ->
                driver.execute(null, "PRAGMA foreign_keys = ON", 0).value
            }

        /** Creates a new file database. Use [existing] when reopening one. */
        fun file(file: File): TestDatabase {
            val driver = newDriver(file)
            PaperTradingDatabase.Schema.create(driver).value
            return wrap(driver)
        }

        /** Opens an already-created database without running schema creation. */
        fun existing(file: File): TestDatabase = wrap(newDriver(file))

        /** Wraps an existing driver, for example after a schema migration. */
        fun wrap(driver: SqlDriver): TestDatabase {
            driver.execute(null, "PRAGMA foreign_keys = ON", 0).value
            return TestDatabase(driver, createDatabase(driver))
        }
    }
}

fun executeRaw(driver: SqlDriver, sql: String) {
    driver.execute(null, sql, 0).value
}

suspend fun TestDatabase.initializeWallet(now: Instant): Wallet = walletStore.initialize(now)

suspend fun TestDatabase.openLimitOrder(
    now: Instant,
    localOrderId: String = "seeded-order",
    side: OrderSide = OrderSide.BUY,
    limitPrice: String = "45000",
    quantity: String = "0.1",
): Wallet {
    val order = LimitOrder(
        localOrderId = localOrderId,
        side = side,
        limitPrice = Decimal.parse(limitPrice),
        quantity = Decimal.parse(quantity),
        usdValue = Decimal.parse(limitPrice) * Decimal.parse(quantity),
        reservedCostBasis = Decimal.ZERO,
        filledQuantity = Decimal.ZERO,
        status = LimitOrderStatus.OPEN,
        createdAt = now,
        updatedAt = now,
    )
    return walletStore.reserveLimitOrder(order, now)
}
