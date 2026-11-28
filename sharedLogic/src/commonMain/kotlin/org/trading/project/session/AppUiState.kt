package org.trading.project.session

import org.trading.project.domain.model.Candle
import org.trading.project.domain.model.EquitySeries
import org.trading.project.domain.model.Interval
import org.trading.project.domain.model.LimitOrder
import org.trading.project.domain.model.OrderBookState
import org.trading.project.domain.model.OrderSide
import org.trading.project.domain.model.OrderType
import org.trading.project.domain.model.Portfolio
import org.trading.project.domain.model.PriceAvailability
import org.trading.project.domain.model.PriceSnapshot
import org.trading.project.domain.model.TickerStatistics
import org.trading.project.domain.model.Trade
import org.trading.project.domain.model.TradeTick
import org.trading.project.domain.model.ValuationQuote
import org.trading.project.domain.model.Wallet
import org.trading.project.domain.math.YearToDateStats
import org.trading.project.domain.math.TradeMath

data class AppUiState(
    val wallet: Wallet? = null,
    val portfolio: Portfolio? = null,
    val candles: List<Candle> = emptyList(),
    val selectedInterval: Interval = Interval.ONE_DAY,
    val chartLoading: Boolean = false,
    val chartCached: Boolean = false,
    val chartError: String? = null,
    val livePrice: PriceSnapshot? = null,
    val displayQuote: ValuationQuote? = null,
    val connected: Boolean = false,
    val foreground: Boolean = true,
    val hasInternetConnection: Boolean = true,
    val ticker: TickerStatistics? = null,
    val tickerStale: Boolean = true,
    val selectedSide: OrderSide = OrderSide.BUY,
    val selectedOrderType: OrderType = OrderType.MARKET,
    val amountInput: String = "",
    val inputError: String? = null,
    val priceInput: String = "",
    val priceInputError: String? = null,
    val totalInput: String = "",
    val totalInputError: String? = null,
    val submitting: Boolean = false,
    val lastFill: Trade? = null,
    val message: String? = null,
    val ledger: List<Trade> = emptyList(),
    val equitySeries: EquitySeries = EquitySeries.Empty,
    val ytdStats: YearToDateStats? = null,
    val ledgerNextBeforeId: Long? = null,
    val ledgerLoading: Boolean = false,
    val ledgerError: String? = null,
    val topUpAmountInput: String = "",
    val topUpSubmitting: Boolean = false,
    val withdrawAmountInput: String = "",
    val withdrawSubmitting: Boolean = false,
    val orderBookState: OrderBookState = OrderBookState.Loading,
    val recentTrades: List<TradeTick> = emptyList(),
    val tradesConnected: Boolean = false,
    val openOrders: List<LimitOrder> = emptyList(),
    val insufficientBalance: Boolean = false,
    val modifyOrderId: String? = null,
    val modifyPriceInput: String = "",
    val modifyQuantityInput: String = "",
    val modifyTotalInput: String = "",
    val modifySubmitting: Boolean = false,
    val modifyError: String? = null,
) {
    /** Live only while [livePrice] is present; a retained [displayQuote] is stale, never live. */
    val priceAvailability: PriceAvailability
        get() = when {
            livePrice != null -> PriceAvailability.LIVE
            displayQuote != null -> PriceAvailability.STALE
            else -> PriceAvailability.UNAVAILABLE
        }

    val canSubmitOrder: Boolean
        get() {
            if (priceAvailability != PriceAvailability.LIVE || submitting || wallet == null) return false
            return if (selectedOrderType == OrderType.LIMIT) {
                hasInternetConnection && !insufficientBalance &&
                    amountInput.isNotEmpty() && priceInput.isNotEmpty() && totalInput.isNotEmpty() &&
                    TradeMath.parseBtcAmount(amountInput) != null &&
                    TradeMath.parseAmount(priceInput) != null &&
                    TradeMath.parseAmount(totalInput) != null
            } else {
                inputError == null && amountInput.isNotEmpty()
            }
        }

    val canConfirmTopUp: Boolean
        get() = !topUpSubmitting && wallet != null && TradeMath.parseAmount(topUpAmountInput) != null

    val canConfirmWithdraw: Boolean
        get() {
            if (withdrawSubmitting) return false
            val balance = wallet?.usdBalance ?: return false
            val amount = TradeMath.parseAmount(withdrawAmountInput) ?: return false
            return amount <= balance
        }

    companion object {
        /** Prints kept for the Market screen tape; matches the order-book depth so both tabs match height. */
        const val TRADE_TAPE_LIMIT = 20
    }
}
