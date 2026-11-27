package org.trading.project.integration

import java.io.File
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import org.trading.project.data.persistence.SqlDelightWalletStore

class LedgerPaginationIntegrationTest {

    private var temporaryFile: File? = null

    @AfterTest
    fun tearDown() {
        temporaryFile?.let(TestDatabase::deleteTemp)
    }

    @Test
    fun pagesNewestFirstWithKeysetCursors() = runTest {
        TestDatabase.memory().use { database ->
            val store = SqlDelightWalletStore(database.db)
            store.initialize(TEST_NOW)
            seedTrades(database.db, 120)

            val first = store.ledgerPage()
            assertEquals((120L downTo 71L).toList(), first.trades.map { it.ledgerId })
            assertEquals(71L, first.nextBeforeLedgerId)

            val second = store.ledgerPage(first.nextBeforeLedgerId)
            assertEquals((70L downTo 21L).toList(), second.trades.map { it.ledgerId })
            assertEquals(21L, second.nextBeforeLedgerId)

            val third = store.ledgerPage(second.nextBeforeLedgerId)
            assertEquals((20L downTo 1L).toList(), third.trades.map { it.ledgerId })
            assertNull(third.nextBeforeLedgerId)

            val fourth = store.ledgerPage(null)
            assertEquals(50, fourth.trades.size)
            assertTrue(fourth.trades.all { it.ledgerId in 71L..120L })
        }
    }

    @Test
    fun emptyLedgerReturnsAnEmptyPage() = runTest {
        TestDatabase.memory().use { database ->
            val store = SqlDelightWalletStore(database.db)
            store.initialize(TEST_NOW)

            val page = store.ledgerPage()

            assertTrue(page.trades.isEmpty())
            assertNull(page.nextBeforeLedgerId)
        }
    }

    @Test
    fun reopenPreservesLedgerOrderAndPageBoundaries() = runTest {
        val file = TestDatabase.tempFile()
        temporaryFile = file

        TestDatabase.file(file).use { database ->
            val store = SqlDelightWalletStore(database.db)
            store.initialize(TEST_NOW)
            seedTrades(database.db, 120)
        }

        TestDatabase.existing(file).use { reopened ->
            val store = SqlDelightWalletStore(reopened.db)

            val first = store.ledgerPage()
            assertEquals((120L downTo 71L).toList(), first.trades.map { it.ledgerId })
            assertEquals(71L, first.nextBeforeLedgerId)

            val second = store.ledgerPage(first.nextBeforeLedgerId)
            assertEquals((70L downTo 21L).toList(), second.trades.map { it.ledgerId })
        }
    }
}
