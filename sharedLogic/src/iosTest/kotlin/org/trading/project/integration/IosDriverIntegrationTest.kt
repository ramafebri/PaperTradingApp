package org.trading.project.integration

import app.cash.sqldelight.driver.native.NativeSqliteDriver
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.time.Instant
import kotlinx.coroutines.test.runTest
import org.trading.project.data.persistence.PaperTradingDatabase
import org.trading.project.data.persistence.SqlDelightWalletStore
import org.trading.project.data.persistence.createDatabase
import org.trading.project.domain.model.Decimal

/**
 * Runs on the iOS simulator. Windows hosts cannot execute this source set.
 */
class IosDriverIntegrationTest {

    @Test
    fun nativeDriverPersistsTheWalletAcrossReopen() = runTest {
        val name = "paper-trading-integration-${Random.nextLong()}.db"
        val now = Instant.fromEpochMilliseconds(1_700_000_000_000)

        val firstDriver = NativeSqliteDriver(PaperTradingDatabase.Schema, name)
        try {
            val firstStore = SqlDelightWalletStore(createDatabase(firstDriver))
            val wallet = firstStore.initialize(now)
            assertEquals(0, wallet.usdBalance.compareTo(Decimal.fromLong(10_000)))
            assertEquals(0, wallet.revision)
        } finally {
            firstDriver.close()
        }

        val secondDriver = NativeSqliteDriver(PaperTradingDatabase.Schema, name)
        try {
            val reopened = SqlDelightWalletStore(createDatabase(secondDriver))
            val wallet = reopened.wallet()
            assertNotNull(wallet)
            assertEquals(0, wallet.usdBalance.compareTo(Decimal.fromLong(10_000)))
        } finally {
            secondDriver.close()
        }
    }
}
