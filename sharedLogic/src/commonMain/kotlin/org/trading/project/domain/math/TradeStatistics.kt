package org.trading.project.domain.math

import kotlin.time.Instant
import org.trading.project.domain.model.Decimal
import org.trading.project.domain.model.OrderSide
import org.trading.project.domain.model.Trade
import org.trading.project.domain.model.divide34
import org.trading.project.domain.model.roundedForDisplay

data class YearToDateStats(
    val totalOrders: Int,
    val totalVolumeUsd: Decimal,
    val closedTrades: Int,
    val wins: Int,
    val losses: Int,
) {
    val winRatePercent: Decimal?
        get() = if (closedTrades == 0) {
            null
        } else {
            divide34(
                Decimal.fromLong(wins.toLong() * 100),
                Decimal.fromLong(closedTrades.toLong()),
            ).roundedForDisplay(2)
        }
}

object TradeStatistics {

    fun yearToDate(tradesAscending: List<Trade>, yearStart: Instant): YearToDateStats {
        val position = CostBasisPosition()
        var totalOrders = 0
        var totalVolumeUsd = Decimal.ZERO
        var wins = 0
        var losses = 0
        for (trade in tradesAscending) {
            val closedTradeWon = trade.applyTo(position)
            if (trade.recordedAt < yearStart) continue

            totalOrders++
            totalVolumeUsd += trade.usdAmount
            when (closedTradeWon) {
                true -> wins++
                false -> losses++
                null -> Unit
            }
        }
        return YearToDateStats(
            totalOrders = totalOrders,
            totalVolumeUsd = totalVolumeUsd,
            closedTrades = wins + losses,
            wins = wins,
            losses = losses,
        )
    }
}

private class CostBasisPosition(
    var btcBalance: Decimal = Decimal.ZERO,
    var costBasis: Decimal = Decimal.ZERO,
)

private fun Trade.applyTo(position: CostBasisPosition): Boolean? = when (side) {
    OrderSide.BUY -> {
        position.btcBalance += btcQuantity
        position.costBasis += usdAmount
        null
    }
    OrderSide.SELL -> {
        val relieved = divide34(position.costBasis * btcQuantity, position.btcBalance)
        position.btcBalance -= btcQuantity
        position.costBasis = if (position.btcBalance.isZero()) Decimal.ZERO else position.costBasis - relieved
        usdAmount > relieved
    }
}
