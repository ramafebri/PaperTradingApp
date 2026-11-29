package org.trading.project.integration

import java.io.File
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.trading.project.domain.model.Decimal
import org.trading.project.domain.model.OrderType
import org.trading.project.session.AppIntent

class LimitOrderSessionIntegrationTest {

    private var temporaryFile: File? = null

    @AfterTest
    fun tearDown() {
        temporaryFile?.let(TestDatabase::deleteTemp)
    }

    @Test
    fun placingAndModifyingALimitOrderPersistsReservationAndStatusChanges() =
        sessionTest { harness, database ->
            harness.emitConnected(1)
            harness.emitTick("50000")
            awaitUntil("live price") {
                harness.state.value.priceAvailability == org.trading.project.domain.model.PriceAvailability.LIVE
            }

            harness.dispatch(AppIntent.SelectOrderType(OrderType.LIMIT))
            harness.dispatch(AppIntent.PriceChanged("45000"))
            harness.dispatch(AppIntent.AmountChanged("0.1"))
            harness.dispatch(AppIntent.SubmitOrder)
            awaitUntil("open order", detail = {
                harness.state.value.limitOrderDiagnostics()
            }) {
                harness.state.value.openOrders.size == 1
            }

            val first = harness.state.value.openOrders.single()
            assertEquals("order-1", first.localOrderId)
            assertWallet(database.db, usd = "5500", btc = "0", costBasis = "0", realizedPnl = "0", revision = 1)

            harness.dispatch(AppIntent.ModifyLimitOrder(first.localOrderId))
            harness.dispatch(AppIntent.ModifyPriceChanged("46000"))
            harness.dispatch(AppIntent.ConfirmModifyOrder)
            awaitUntil("modified order", detail = {
                harness.state.value.limitOrderDiagnostics()
            }) {
                harness.state.value.openOrders.singleOrNull()?.limitPrice == Decimal.parse("46000")
            }

            val modified = harness.state.value.openOrders.single()
            assertEquals("order-2", modified.localOrderId)
            assertEquals("CANCELLED", cancelledStatus(database, "order-1"))
            assertWallet(database.db, usd = "5400", btc = "0", costBasis = "0", realizedPnl = "0", revision = 3)
            assertEquals(1, database.db.limitOrderQueries.selectOpenOrders().executeAsList().size)
        }

    @Test
    fun modifySheetSeedsTotalWithAtMostTwoDecimalsAndAllowsDeletingLastCharacter() =
        sessionTest { harness, _ ->
            harness.emitConnected(1)
            harness.emitTick("50000")
            awaitUntil("live price") {
                harness.state.value.priceAvailability == org.trading.project.domain.model.PriceAvailability.LIVE
            }

            harness.dispatch(AppIntent.SelectOrderType(OrderType.LIMIT))
            harness.dispatch(AppIntent.PriceChanged("59000"))
            harness.dispatch(AppIntent.AmountChanged("0.02098305"))
            harness.dispatch(AppIntent.SubmitOrder)
            awaitUntil("open order", detail = {
                harness.state.value.limitOrderDiagnostics()
            }) {
                harness.state.value.openOrders.size == 1
            }

            val order = harness.state.value.openOrders.single()
            assertEquals("1237.99995", order.usdValue.toPlainString())

            harness.dispatch(AppIntent.ModifyLimitOrder(order.localOrderId))
            val seededTotal = harness.state.value.modifyTotalInput
            assertTrue(
                Regex("^[0-9]+(?:\\.[0-9]{1,2})?$").matches(seededTotal),
                "Total should have at most two decimals but was $seededTotal",
            )

            val shortened = seededTotal.dropLast(1)
            harness.dispatch(AppIntent.ModifyTotalChanged(shortened))
            assertEquals(shortened, harness.state.value.modifyTotalInput)
        }

    @Test
    fun openOrdersAreRestoredAfterProcessRestart() {
        val file = TestDatabase.tempFile()
        temporaryFile = file
        runBlocking {
            TestDatabase.file(file).use { database ->
                database.walletStore.initialize(TEST_NOW)
                database.openLimitOrder(TEST_NOW, localOrderId = "restored-order")
            }
        }

        sessionTestOn(
            database = TestDatabase.existing(file),
            foreground = false,
        ) { harness, database ->
            awaitUntil("restored open order") { harness.state.value.openOrders.size == 1 }
            val restored = harness.state.value.openOrders.single()
            assertEquals("restored-order", restored.localOrderId)
            assertEquals("45000", restored.limitPrice.toPlainString())
            assertEquals(1, database.db.limitOrderQueries.selectOpenOrders().executeAsList().size)
            assertTrue(restored.status.name == "OPEN")
        }
    }

    private fun cancelledStatus(database: TestDatabase, orderId: String): String? =
        database.db.limitOrderQueries.selectByOrderId(orderId).executeAsOneOrNull()?.status
}
