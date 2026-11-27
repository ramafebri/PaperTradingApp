package org.trading.project.integration

import java.io.File
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import org.trading.project.data.persistence.PaperTradingDatabase
import org.trading.project.data.persistence.SqlDelightWalletStore
import org.trading.project.domain.math.WalletTransition
import org.trading.project.domain.model.AmountUnit
import org.trading.project.domain.model.Decimal
import org.trading.project.domain.model.OrderSide

class MigrationIntegrationTest {

    private var temporaryFile: File? = null

    @AfterTest
    fun tearDown() {
        temporaryFile?.let(TestDatabase::deleteTemp)
    }

    @Test
    fun migratingV1ToV4PreservesWalletTradesAndCandles() = runTest {
        val file = TestDatabase.tempFile()
        temporaryFile = file
        val driver = TestDatabase.newDriver(file)
        try {
            createV1Schema(driver)
            seedV1Data(driver)

            PaperTradingDatabase.Schema.migrate(driver, 1, 4).value

            TestDatabase.wrap(driver).use { migrated ->
                val wallet = migrated.db.walletQueries.selectWallet().executeAsOne()
                assertEquals(0, wallet.usd_balance.compareTo(Decimal.parse("8500.25")))
                assertEquals(0, wallet.btc_balance.compareTo(Decimal.parse("0.5")))
                assertEquals(0, wallet.remaining_cost_basis.compareTo(Decimal.parse("7000")))
                assertEquals(0, wallet.realized_pnl.compareTo(Decimal.parse("125")))
                assertEquals(4, wallet.revision)
                assertEquals(0, wallet.reserved_usd.compareTo(Decimal.ZERO))
                assertEquals(0, wallet.reserved_btc.compareTo(Decimal.ZERO))
                assertEquals(0, wallet.reserved_cost_basis.compareTo(Decimal.ZERO))

                val trade = migrated.db.walletQueries.selectTradeByOrderId("legacy-1").executeAsOneOrNull()
                assertEquals("BUY", trade?.side)
                assertEquals(0, trade?.btc_quantity?.compareTo(Decimal.parse("0.1")))

                val candles = migrated.db.candleQueries.selectCandles("BTCUSDT", "1m").executeAsList()
                assertEquals(1, candles.size)
                assertEquals(0, candles.single().close_price.compareTo(Decimal.parse("50500")))

                assertTrue(migrated.db.cashFlowQueries.selectCashFlows().executeAsList().isEmpty())
                assertTrue(migrated.db.equityPointQueries.selectAllEquityPoints().executeAsList().isEmpty())
                assertTrue(migrated.db.limitOrderQueries.selectOpenOrders().executeAsList().isEmpty())
                assertWallet(migrated.db, usd = "8500.25", btc = "0.5", costBasis = "7000", realizedPnl = "125", revision = 4)
            }
        } finally {
            driver.close()
        }
    }

    @Test
    fun migratedDatabaseStillCommitsTradesAndEnforcesAppendOnlyLedger() = runTest {
        val file = TestDatabase.tempFile()
        temporaryFile = file
        val driver = TestDatabase.newDriver(file)
        try {
            createV1Schema(driver)
            seedV1Data(driver)
            PaperTradingDatabase.Schema.migrate(driver, 1, 4).value

            TestDatabase.wrap(driver).use { migrated ->
                val store = SqlDelightWalletStore(migrated.db)
                val wallet = store.initialize(TEST_NOW)
                assertEquals("series-start", migrated.db.cashFlowQueries.selectSeriesStart().executeAsOne().idempotency_key)

                store.commit(
                    WalletTransition.create(
                        wallet,
                        orderRequest("after-migration", OrderSide.BUY, "100", AmountUnit.USD),
                        snapshot("50000"),
                        TEST_NOW,
                    ),
                )

                assertWallet(migrated.db, usd = "8400.25", btc = "0.502", costBasis = "7100", realizedPnl = "125", revision = 5)
                assertEquals(2, tradeCount(migrated.db))

                assertFailsWith<Exception> {
                    executeRaw(driver, "DELETE FROM trade")
                }
                assertEquals(2, tradeCount(migrated.db))
            }
        } finally {
            driver.close()
        }
    }

    private fun createV1Schema(driver: app.cash.sqldelight.db.SqlDriver) {
        V1_SCHEMA.forEach { executeRaw(driver, it) }
    }

    private fun seedV1Data(driver: app.cash.sqldelight.db.SqlDriver) {
        executeRaw(
            driver,
            """
            INSERT INTO wallet (
                id, usd_balance, btc_balance, remaining_cost_basis, realized_pnl,
                revision, created_at_epoch_ms, updated_at_epoch_ms
            ) VALUES (1, '8500.25', '0.5', '7000', '125', 4, 1000, 2000)
            """.trimIndent(),
        )
        executeRaw(
            driver,
            """
            INSERT INTO trade (
                local_order_id, wallet_id, side, execution_price, btc_quantity, usd_amount,
                fee_usd, price_source_at_epoch_ms, price_received_at_epoch_ms, recorded_at_epoch_ms
            ) VALUES ('legacy-1', 1, 'BUY', '50000', '0.1', '5000', '0', 1000, 1000, 1000)
            """.trimIndent(),
        )
        executeRaw(
            driver,
            """
            INSERT INTO candle_cache (
                symbol, interval_code, last_cache_write_at_epoch_ms, last_rest_refresh_at_epoch_ms
            ) VALUES ('BTCUSDT', '1m', 1000, 1000)
            """.trimIndent(),
        )
        executeRaw(
            driver,
            """
            INSERT INTO candle (
                symbol, interval_code, open_time_epoch_ms, close_time_epoch_ms,
                open_price, high_price, low_price, close_price, base_asset_volume
            ) VALUES ('BTCUSDT', '1m', 1000, 61000, '50000', '51000', '49000', '50500', '1.5')
            """.trimIndent(),
        )
    }

    private companion object {
        val V1_SCHEMA = listOf(
            """
            CREATE TABLE wallet (
                id INTEGER NOT NULL PRIMARY KEY CHECK (id = 1),
                usd_balance TEXT NOT NULL,
                btc_balance TEXT NOT NULL,
                remaining_cost_basis TEXT NOT NULL,
                realized_pnl TEXT NOT NULL,
                revision INTEGER NOT NULL DEFAULT 0,
                created_at_epoch_ms INTEGER NOT NULL,
                updated_at_epoch_ms INTEGER NOT NULL
            )
            """.trimIndent(),
            """
            CREATE TABLE trade (
                ledger_id INTEGER NOT NULL PRIMARY KEY AUTOINCREMENT,
                local_order_id TEXT NOT NULL UNIQUE,
                wallet_id INTEGER NOT NULL DEFAULT 1,
                side TEXT NOT NULL CHECK (side IN ('BUY', 'SELL')),
                execution_price TEXT NOT NULL,
                btc_quantity TEXT NOT NULL,
                usd_amount TEXT NOT NULL,
                fee_usd TEXT NOT NULL DEFAULT '0' CHECK (fee_usd = '0'),
                price_source_at_epoch_ms INTEGER NOT NULL,
                price_received_at_epoch_ms INTEGER NOT NULL,
                recorded_at_epoch_ms INTEGER NOT NULL,
                FOREIGN KEY (wallet_id) REFERENCES wallet(id) ON DELETE RESTRICT
            )
            """.trimIndent(),
            """
            CREATE TRIGGER trade_append_only_update
            BEFORE UPDATE ON trade
            BEGIN
                SELECT RAISE(ABORT, 'trade ledger is append-only');
            END
            """.trimIndent(),
            """
            CREATE TRIGGER trade_append_only_delete
            BEFORE DELETE ON trade
            BEGIN
                SELECT RAISE(ABORT, 'trade ledger is append-only');
            END
            """.trimIndent(),
            """
            CREATE TABLE candle_cache (
                symbol TEXT NOT NULL CHECK (symbol = 'BTCUSDT'),
                interval_code TEXT NOT NULL CHECK (interval_code IN ('1m', '15m', '1h', '1d', '1w', '1M')),
                last_cache_write_at_epoch_ms INTEGER NOT NULL,
                last_rest_refresh_at_epoch_ms INTEGER,
                PRIMARY KEY (symbol, interval_code)
            )
            """.trimIndent(),
            """
            CREATE TABLE candle (
                symbol TEXT NOT NULL,
                interval_code TEXT NOT NULL,
                open_time_epoch_ms INTEGER NOT NULL,
                close_time_epoch_ms INTEGER NOT NULL,
                open_price TEXT NOT NULL,
                high_price TEXT NOT NULL,
                low_price TEXT NOT NULL,
                close_price TEXT NOT NULL,
                base_asset_volume TEXT NOT NULL,
                PRIMARY KEY (symbol, interval_code, open_time_epoch_ms),
                FOREIGN KEY (symbol, interval_code) REFERENCES candle_cache(symbol, interval_code) ON DELETE CASCADE,
                CHECK (close_time_epoch_ms > open_time_epoch_ms)
            )
            """.trimIndent(),
        )
    }
}
