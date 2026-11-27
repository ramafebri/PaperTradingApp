package org.trading.project.integration

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SessionLifecycleIntegrationTest {

    @Test
    fun repeatedForegroundCyclesKeepExactlyOnePriceSubscription() {
        val ticker = TestTickerSource()
        val candles = TestCandleRemoteSource()
        sessionTest(
            foreground = false,
            tickerSource = ticker,
            candleRemote = candles,
        ) { harness, _ ->
            awaitUntil("initial idle state") { harness.priceFeed.activeCollectors == 0 }
            assertEquals(0, harness.priceFeed.activeCollectors)

            harness.setForeground(true)
            awaitUntil("live subscription") { harness.priceFeed.activeCollectors == 1 }
            val afterFirstForeground = harness.priceFeed.totalSubscriptions

            repeat(3) {
                harness.setForeground(false)
                awaitUntil("subscription cancelled") { harness.priceFeed.activeCollectors == 0 }
                harness.setForeground(true)
                awaitUntil("single subscription") { harness.priceFeed.activeCollectors == 1 }
            }

            assertEquals(afterFirstForeground + 3, harness.priceFeed.totalSubscriptions)
            assertEquals(1, harness.priceFeed.activeCollectors)

            harness.setForeground(false)
            awaitUntil("final cancel") { harness.priceFeed.activeCollectors == 0 }
            assertTrue(ticker.calls >= 1)
            assertTrue(candles.calls >= 1)
        }
    }

    @Test
    fun backgroundingInvalidatesExecutionAndResumeRequiresANewTick() {
        sessionTest { harness, _ ->
            harness.emitConnected(1)
            harness.emitTick("50000")
            awaitUntil("live price") {
                harness.state.value.priceAvailability == org.trading.project.domain.model.PriceAvailability.LIVE
            }

            harness.setForeground(false)
            awaitUntil("execution invalidated") {
                !harness.state.value.foreground &&
                    harness.state.value.latestPrice == null &&
                    harness.state.value.priceAvailability ==
                    org.trading.project.domain.model.PriceAvailability.UNAVAILABLE
            }

            harness.setForeground(true)
            awaitUntil("new session has no price") { harness.priceFeed.activeCollectors == 1 }
            assertTrue(harness.state.value.latestPrice == null)
        }
    }
}
