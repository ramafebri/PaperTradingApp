package org.trading.project.domain.math

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant
import org.trading.project.domain.model.AmountPreset
import org.trading.project.domain.model.Decimal
import org.trading.project.domain.model.OrderSide
import org.trading.project.domain.model.Wallet
import org.trading.project.domain.model.divide34

class TradeMathTest {
    @Test
    fun divisionUsesThirtyFourDigitsTowardsZero() {
        assertEquals("0.3333333333333333333333333333333333", divide34(Decimal.ONE, Decimal.parse("3")).toPlainString())
        assertEquals("-0.3333333333333333333333333333333333", divide34(Decimal.parse("-1"), Decimal.parse("3")).toPlainString())
    }

    @Test
    fun amountParsingRejectsUnsafeFormats() {
        assertEquals("12.34", TradeMath.parseAmount("12.34")?.toPlainString())
        listOf("", "0", "-1", "+1", "1e2", "1,000", "1.234", ".5", "01").forEach { assertNull(TradeMath.parseAmount(it), it) }
    }

    @Test
    fun btcAmountParsingAllowsEightDecimals() {
        assertEquals("0.00000001", TradeMath.parseBtcAmount("0.00000001")?.toPlainString())
        assertEquals("1.12345678", TradeMath.parseBtcAmount("1.12345678")?.toPlainString())
        listOf("", "0", "-1", "+1", "1e2", "1,000", "1.123456789", ".5", "01").forEach { assertNull(TradeMath.parseBtcAmount(it), it) }
    }

    @Test
    fun maxSellFloorsToSatoshisAndLeavesDust() {
        val wallet = wallet(btc = "0.123456789")
        val amount = TradeMath.preset(OrderSide.SELL, AmountPreset.MAX, wallet)
        assertEquals("0.12345678", amount.toPlainString())
        assertTrue(amount < wallet.btcBalance)
    }

    @Test
    fun buyPresetFloorsUsdFractionToCents() {
        val wallet = wallet(btc = "0", usd = "100.999")
        assertEquals("50.49", TradeMath.preset(OrderSide.BUY, AmountPreset.HALF, wallet).toPlainString())
        assertEquals("75.74", TradeMath.preset(OrderSide.BUY, AmountPreset.THREE_QUARTERS, wallet).toPlainString())
        assertEquals("100.99", TradeMath.preset(OrderSide.BUY, AmountPreset.MAX, wallet).toPlainString())
    }

    @Test
    fun displayRoundingDoesNotMutateStoredValue() {
        val value = Decimal.parse("1.235")
        assertEquals("1.24", TradeMath.displayUsd(value))
        assertEquals("1.24", TradeMath.displayPercentage(value))
        assertEquals("1.235", value.toPlainString())
    }

    @Test
    fun usdAmountFormatsWithCurrencyGroupingAndSign() {
        assertEquals("\$0.00", TradeMath.displayUsdAmount(Decimal.ZERO))
        assertEquals("\$1.24", TradeMath.displayUsdAmount(Decimal.parse("1.235")))
        assertEquals("\$10,000.00", TradeMath.displayUsdAmount(Decimal.fromLong(10_000)))
        assertEquals("\$1,234,567.89", TradeMath.displayUsdAmount(Decimal.parse("1234567.891")))
        assertEquals("-\$5.00", TradeMath.displayUsdAmount(Decimal.parse("-5")))
        assertEquals("\$1,000.00", TradeMath.displayUsdAmount(Decimal.parse("999.999")))
    }

    @Test
    fun signedUsdAmountAddsPlusOnlyForPositivePnl() {
        assertEquals("+\$5.00", TradeMath.displaySignedUsdAmount(Decimal.parse("5")))
        assertEquals("-\$5.00", TradeMath.displaySignedUsdAmount(Decimal.parse("-5")))
        assertEquals("\$0.00", TradeMath.displaySignedUsdAmount(Decimal.ZERO))
    }

    @Test
    fun signedPercentRoundsForDisplayAndSignsOnlyANonZeroPositive() {
        assertEquals("+9.46%", TradeMath.displaySignedPercent(Decimal.parse("9.4640625")))
        assertEquals("-4.20%", TradeMath.displaySignedPercent(Decimal.parse("-4.2")))
        assertEquals("0.00%", TradeMath.displaySignedPercent(Decimal.ZERO))
        assertEquals("0.00%", TradeMath.displaySignedPercent(Decimal.parse("0.001")))
    }

    @Test
    fun btcAmountKeepsEightDecimalsAndTrimsTrailingZeros() {
        assertEquals("3.515511", TradeMath.displayBtcAmount(Decimal.parse("3.515511")))
        assertEquals("0.08889", TradeMath.displayBtcAmount(Decimal.parse("0.08889000")))
        assertEquals("0.00000001", TradeMath.displayBtcAmount(Decimal.parse("0.00000001")))
        assertEquals("1234.5", TradeMath.displayBtcAmount(Decimal.parse("1234.5")))
        assertEquals("0", TradeMath.displayBtcAmount(Decimal.ZERO))
    }

    @Test
    fun btcAmountRoundsForDisplayWithoutMutatingStoredValue() {
        val value = Decimal.parse("0.123456789")
        assertEquals("0.12345679", TradeMath.displayBtcAmount(value))
        assertEquals("0.123456789", value.toPlainString())
    }

    @Test
    fun compactUsdSwitchesUnitAtEachThousandBoundary() {
        assertEquals("\$999.00", TradeMath.displayCompactUsd(Decimal.parse("999")))
        assertEquals("1.00K", TradeMath.displayCompactUsd(Decimal.parse("1000")))
        assertEquals("21.84K", TradeMath.displayCompactUsd(Decimal.parse("21841.48")))
        assertEquals("566.67M", TradeMath.displayCompactUsd(Decimal.parse("566674412.08123")))
        assertEquals("1.33B", TradeMath.displayCompactUsd(Decimal.parse("1332000000")))
        assertEquals("\$0.00", TradeMath.displayCompactUsd(Decimal.ZERO))
    }

    @Test
    fun compactUsdRoundingPromotesToTheNextUnit() {
        assertEquals("1.00B", TradeMath.displayCompactUsd(Decimal.parse("999999000")))
        assertEquals("1.33B", TradeMath.displayCompactUsd(Decimal.parse("1329999999")))
        assertEquals("-1.33B", TradeMath.displayCompactUsd(Decimal.parse("-1332000000")))
    }

    @Test
    fun groupedAmountOmitsTheCurrencyMarkAndKeepsGrouping() {
        assertEquals("21,841.48", TradeMath.displayGroupedAmount(Decimal.parse("21841.48")))
        assertEquals("0.50", TradeMath.displayGroupedAmount(Decimal.parse("0.5")))
        assertEquals("1,000,000.00", TradeMath.displayGroupedAmount(Decimal.parse("999999.999")))
        assertEquals("-5.00", TradeMath.displayGroupedAmount(Decimal.parse("-5")))
    }

    private fun wallet(btc: String, usd: String = "10000") = Wallet(
        usdBalance = Decimal.parse(usd),
        btcBalance = Decimal.parse(btc),
        remainingCostBasis = Decimal.ZERO,
        realizedPnl = Decimal.ZERO,
        revision = 0,
        createdAt = Instant.fromEpochMilliseconds(1),
        updatedAt = Instant.fromEpochMilliseconds(1),
    )
}
