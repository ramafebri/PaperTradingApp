package org.trading.project.integration

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant
import kotlinx.coroutines.test.runTest
import org.trading.project.data.persistence.SqlDelightEquitySeriesStore
import org.trading.project.data.persistence.SqlDelightWalletStore
import org.trading.project.domain.math.PortfolioAccounting
import org.trading.project.domain.math.WalletTransition
import org.trading.project.domain.model.AmountUnit
import org.trading.project.domain.model.Candle
import org.trading.project.domain.model.Decimal
import org.trading.project.domain.model.Interval
import org.trading.project.domain.model.LimitOrder
import org.trading.project.domain.model.LimitOrderStatus
import org.trading.project.domain.model.OrderSide
import org.trading.project.domain.model.ValuationQuote
import org.trading.project.session.AppIntent

class EquitySeriesIntegrationTest {

    @Test
    fun rebuildDerivesDailyPointsFromTradesAndCashFlows() = runTest {
        TestDatabase.memory().use { database ->
            val walletStore = SqlDelightWalletStore(database.db)
            val seriesStore = SqlDelightEquitySeriesStore(database.db)
            walletStore.initialize(TEST_NOW)

            walletStore.topUpUsd(Decimal.parse("1000"), TEST_NOW.plus(1.hours), "deposit-1")
            walletStore.commit(
                WalletTransition.create(
                    walletStore.wallet()!!,
                    orderRequest("buy-1", OrderSide.BUY, "5000", AmountUnit.USD),
                    snapshot("50000"),
                    TEST_NOW.plus(2.hours),
                ),
            )

            val dayOneOpen = 1_700_006_400_000L
            val dayTwoOpen = dayOneOpen + 86_400_000L
            val now = Instant.fromEpochMilliseconds(dayTwoOpen + 86_400_000L)
            database.candleStore.refresh(
                Interval.ONE_DAY,
                listOf(
                    dailyCandle(dayOneOpen, "50000"),
                    dailyCandle(dayTwoOpen, "60000"),
                ),
                now,
            )

            val started = seriesStore.rebuild(now, Decimal.parse("60000"))
            assertTrue(started)
            val points = seriesStore.series(Instant.DISTANT_PAST)
            assertEquals(3, points.size)
            // Series start: 10,000 USD, no BTC.
            assertEquity("10000", points[0].totalEquity)
            // Day one close: 1,000 deposited, 5,000 spent on 0.1 BTC; 6,000 + 5,000.
            assertEquity("11000", points[1].totalEquity)
            // Day two close: 6,000 + 0.1 BTC x 60,000.
            assertEquity("12000", points[2].totalEquity)

            // Rebuilding is idempotent.
            seriesStore.rebuild(now, Decimal.parse("60000"))
            assertEquals(3, seriesStore.series(Instant.DISTANT_PAST).size)
        }
    }

    @Test
    fun cashFlowIdempotencyKeyPreventsDoubleApplication() = runTest {
        TestDatabase.memory().use { database ->
            val store = SqlDelightWalletStore(database.db)
            store.initialize(TEST_NOW)

            store.topUpUsd(Decimal.parse("100"), TEST_NOW, "same-key")
            store.topUpUsd(Decimal.parse("100"), TEST_NOW, "same-key")

            assertEquity("10100", store.wallet()!!.usdBalance)
            assertEquals(
                1,
                database.db.cashFlowQueries.selectCashFlows().executeAsList().count { it.kind == "DEPOSIT" },
            )
        }
    }

    @Test
    fun openLimitOrderDoesNotChangeTotalEquity() = runTest {
        TestDatabase.memory().use { database ->
            val store = SqlDelightWalletStore(database.db)
            store.initialize(TEST_NOW)
            val order = LimitOrder(
                localOrderId = "limit-buy",
                side = OrderSide.BUY,
                limitPrice = Decimal.parse("50000"),
                quantity = Decimal.parse("0.1"),
                usdValue = Decimal.parse("5000"),
                reservedCostBasis = Decimal.ZERO,
                filledQuantity = Decimal.ZERO,
                status = LimitOrderStatus.OPEN,
                createdAt = TEST_NOW,
                updatedAt = TEST_NOW,
            )

            val reserved = store.reserveLimitOrder(order, TEST_NOW)

            // The available balance drops, but total equity is unchanged.
            assertEquity("5000", reserved.usdBalance)
            assertEquity("5000", reserved.reservedUsd)
            assertEquity("10000", reserved.totalUsd)
            assertEquity(
                "10000",
                PortfolioAccounting.valuation(
                    reserved,
                    ValuationQuote(Decimal.parse("50000"), TEST_NOW),
                    live = true,
                ).total!!,
            )
        }
    }

    @Test
    fun firstTickCreatesTheSeriesStartPoint() = sessionTest { harness, _ ->
        harness.emitConnected(1)
        harness.emitTick("50000")

        awaitUntil("equity series start point") { harness.state.value.equitySeries.points.isNotEmpty() }
        val point = harness.state.value.equitySeries.points.single()
        assertEquity("10000", point.totalEquity)
    }

    @Test
    fun topUpWritesCashFlowAndUpdatesLiveEquity() = sessionTest { harness, database ->
        harness.emitConnected(1)
        harness.emitTick("50000")
        awaitUntil("live price") {
            harness.state.value.priceAvailability == org.trading.project.domain.model.PriceAvailability.LIVE
        }

        harness.dispatch(AppIntent.TopUpAmountChanged("250.50"))
        harness.dispatch(AppIntent.ConfirmTopUp)

        awaitUntil("wallet top-up") { harness.state.value.wallet?.usdBalance?.compareTo(Decimal.parse("10250.50")) == 0 }
        awaitUntil("live portfolio") {
            harness.state.value.portfolio?.valuation?.total?.compareTo(Decimal.parse("10250.50")) == 0
        }
        val deposits = database.db.cashFlowQueries.selectCashFlows().executeAsList().filter { it.kind == "DEPOSIT" }
        assertEquals(1, deposits.size)
        assertEquity("250.50", deposits.single().usd_amount)
    }

    private fun dailyCandle(openAtEpochMs: Long, closePrice: String): Candle {
        val price = Decimal.parse(closePrice)
        return Candle(
            openTime = Instant.fromEpochMilliseconds(openAtEpochMs),
            closeTime = Instant.fromEpochMilliseconds(openAtEpochMs + 86_400_000L - 1),
            open = price,
            high = price,
            low = price,
            close = price,
            volume = Decimal.ONE,
        )
    }

    private fun assertEquity(expected: String, actual: Decimal) {
        assertEquals(0, actual.compareTo(Decimal.parse(expected)), "equity $actual != $expected")
    }
}
