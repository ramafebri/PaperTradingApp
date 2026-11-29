package org.trading.project.ui.preview

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import kotlin.time.Instant
import kotlin.time.TimeSource
import org.trading.project.domain.math.YearToDateStats
import org.trading.project.domain.model.Candle
import org.trading.project.domain.model.Decimal
import org.trading.project.domain.model.EquityPoint
import org.trading.project.domain.model.EquitySeries
import org.trading.project.domain.model.Interval
import org.trading.project.domain.model.LimitOrder
import org.trading.project.domain.model.LimitOrderStatus
import org.trading.project.domain.model.OrderBook
import org.trading.project.domain.model.OrderBookLevel
import org.trading.project.domain.model.OrderBookState
import org.trading.project.domain.model.OrderSide
import org.trading.project.domain.model.OrderType
import org.trading.project.domain.model.Portfolio
import org.trading.project.domain.model.PriceSnapshot
import org.trading.project.domain.model.TickerStatistics
import org.trading.project.domain.model.Trade
import org.trading.project.domain.model.TradeTick
import org.trading.project.domain.model.Valuation
import org.trading.project.domain.model.ValuationQuote
import org.trading.project.domain.model.Wallet
import org.trading.project.session.AppUiState
import org.trading.project.ui.theme.PaperTradingTheme
import org.trading.project.ui.theme.SecondaryText
import org.trading.project.ui.theme.TradingBackground
import org.trading.project.ui.theme.TradingSurface

internal const val PREVIEW_EPOCH_MILLIS = 1_764_000_000_000L
private const val DAY_MILLIS = 86_400_000L

internal val PREVIEW_INSTANT: Instant = Instant.fromEpochMilliseconds(PREVIEW_EPOCH_MILLIS)

private fun previewUsd(value: Int): Decimal = Decimal.parse("$value.00")

internal fun previewCandles(count: Int = 40, startPrice: Int = 94_000): List<Candle> =
    (0 until count).map { index ->
        val open = startPrice + ((index * 211) % 1_500) - 750
        val close = open + (((index * 97) % 400) - 200)
        val openTime = PREVIEW_EPOCH_MILLIS - (count - index) * DAY_MILLIS
        Candle(
            openTime = Instant.fromEpochMilliseconds(openTime),
            closeTime = Instant.fromEpochMilliseconds(openTime + DAY_MILLIS - 1),
            open = previewUsd(open),
            high = previewUsd(maxOf(open, close) + 120 + index % 40),
            low = previewUsd(minOf(open, close) - 130 - index % 35),
            close = previewUsd(close),
            volume = if (index % 11 == 5) Decimal.ZERO else Decimal.fromLong(4L + (index * 17) % 60),
        )
    }

internal fun previewPriceSnapshot(price: Int = 95_200): PriceSnapshot {
    val candle = Candle(
        openTime = PREVIEW_INSTANT,
        closeTime = Instant.fromEpochMilliseconds(PREVIEW_EPOCH_MILLIS + 60_000L),
        open = previewUsd(price - 50),
        high = previewUsd(price + 80),
        low = previewUsd(price - 90),
        close = previewUsd(price),
        volume = previewUsd(3),
    )
    return PriceSnapshot(
        price = previewUsd(price),
        sourceAt = PREVIEW_INSTANT,
        receivedAt = PREVIEW_INSTANT,
        freshnessMark = TimeSource.Monotonic.markNow(),
        sessionId = 1,
        tickId = 1,
        candle = candle,
    )
}

internal fun previewTicker(changePercent: String = "2.41"): TickerStatistics =
    TickerStatistics(
        changePercent = Decimal.parse(changePercent),
        high = Decimal.parse("96140.50"),
        low = Decimal.parse("94320.80"),
        baseVolume = Decimal.parse("12841.48"),
        quoteVolume = Decimal.parse("1332000000"),
        updatedAt = PREVIEW_INSTANT,
    )

internal fun previewWallet(
    usdBalance: Int = 10_000,
    btcBalance: String = "0.04200000",
    reservedUsd: Int = 0,
    reservedBtc: String = "0.00000000",
): Wallet = Wallet(
    usdBalance = previewUsd(usdBalance),
    btcBalance = Decimal.parse(btcBalance),
    remainingCostBasis = previewUsd(3_200),
    realizedPnl = Decimal.parse("145.50"),
    revision = 7,
    createdAt = PREVIEW_INSTANT,
    updatedAt = PREVIEW_INSTANT,
    reservedUsd = previewUsd(reservedUsd),
    reservedBtc = Decimal.parse(reservedBtc),
    reservedCostBasis = Decimal.ZERO,
)

internal fun previewPortfolio(
    valuation: Valuation = Valuation.Live(
        total = Decimal.parse("10436.40"),
        unrealizedPnl = Decimal.parse("302.85"),
        unrealizedPnlPercent = Decimal.parse("9.46"),
    ),
): Portfolio = Portfolio(
    averageEntry = Decimal.parse("92150.00"),
    valuation = valuation,
)

internal fun previewOrderBook(levels: Int = 12): OrderBook {
    val bids = (0 until levels).map { index ->
        OrderBookLevel(
            price = previewUsd(95_100 - index * 10),
            quantity = Decimal.parse("0.0${(index % 8) + 1}200"),
        )
    }
    val asks = (0 until levels).map { index ->
        OrderBookLevel(
            price = previewUsd(95_110 + index * 10),
            quantity = Decimal.parse("0.0${((index + 3) % 8) + 1}400"),
        )
    }
    return OrderBook(
        bids = bids,
        asks = asks,
        lastUpdateId = 42,
        receivedAt = PREVIEW_INSTANT,
    )
}

internal fun previewLimitOrder(
    id: String = "preview-limit-order",
    side: OrderSide = OrderSide.BUY,
    price: Int = 94_000,
    quantity: String = "0.01000000",
    filledQuantity: String = "0.00000000",
): LimitOrder {
    val limitPrice = previewUsd(price)
    val orderQuantity = Decimal.parse(quantity)
    return LimitOrder(
        localOrderId = id,
        side = side,
        limitPrice = limitPrice,
        quantity = orderQuantity,
        usdValue = limitPrice * orderQuantity,
        reservedCostBasis = if (side == OrderSide.BUY) limitPrice * orderQuantity else Decimal.ZERO,
        filledQuantity = Decimal.parse(filledQuantity),
        status = LimitOrderStatus.OPEN,
        createdAt = PREVIEW_INSTANT,
        updatedAt = PREVIEW_INSTANT,
    )
}

internal fun previewTrade(
    ledgerId: Long = 4L,
    side: OrderSide = OrderSide.BUY,
    price: Int = 94_500,
    quantity: String = "0.00500000",
    offsetMillis: Long = 0L,
): Trade {
    val executionPrice = previewUsd(price)
    val btcQuantity = Decimal.parse(quantity)
    val at = Instant.fromEpochMilliseconds(PREVIEW_EPOCH_MILLIS - offsetMillis)
    return Trade(
        ledgerId = ledgerId,
        localOrderId = "preview-order-$ledgerId",
        side = side,
        executionPrice = executionPrice,
        btcQuantity = btcQuantity,
        usdAmount = executionPrice * btcQuantity,
        feeUsd = Decimal.ZERO,
        priceSourceAt = at,
        priceReceivedAt = at,
        recordedAt = at,
    )
}

internal fun previewTrades(): List<Trade> = listOf(
    previewTrade(
        ledgerId = 4L,
        side = OrderSide.SELL,
        price = 96_800,
        quantity = "0.00400000",
        offsetMillis = 3_600_000L,
    ),
    previewTrade(
        ledgerId = 3L,
        side = OrderSide.BUY,
        price = 94_500,
        quantity = "0.00500000",
        offsetMillis = DAY_MILLIS,
    ),
    previewTrade(
        ledgerId = 2L,
        side = OrderSide.BUY,
        price = 92_150,
        quantity = "0.01000000",
        offsetMillis = 2L * DAY_MILLIS,
    ),
    previewTrade(
        ledgerId = 1L,
        side = OrderSide.SELL,
        price = 91_400,
        quantity = "0.00250000",
        offsetMillis = 3L * DAY_MILLIS,
    ),
)

/** Newest-first prints for the tape preview and the default preview state. */
internal fun previewTradeTicks(count: Int = 20): List<TradeTick> = (0 until count).map { index ->
    val price = 95_200 - (index * 7) % 40
    val quantity = Decimal.parse("0.00${(index % 9) + 1}${(index * 7) % 10}")
    TradeTick(
        price = previewUsd(price),
        quantity = quantity,
        eventAt = Instant.fromEpochMilliseconds(PREVIEW_EPOCH_MILLIS - index * 1_300L),
        receivedAt = Instant.fromEpochMilliseconds(PREVIEW_EPOCH_MILLIS - index * 1_300L),
        freshnessMark = TimeSource.Monotonic.markNow(),
        sessionId = 1,
        tradeId = (count - index).toLong(),
        isBuyerMaker = index % 3 == 1,
    )
}

internal fun previewYtdStats(): YearToDateStats = YearToDateStats(
    totalOrders = 24,
    totalVolumeUsd = Decimal.parse("58240.00"),
    closedTrades = 12,
    wins = 8,
    losses = 4,
)

internal fun previewEquitySeries(): EquitySeries = EquitySeries(
    points = listOf(
        EquityPoint(Instant.fromEpochMilliseconds(PREVIEW_EPOCH_MILLIS - 5L * DAY_MILLIS), Decimal.parse("10000.00")),
        EquityPoint(Instant.fromEpochMilliseconds(PREVIEW_EPOCH_MILLIS - 4L * DAY_MILLIS), Decimal.parse("10180.00")),
        EquityPoint(Instant.fromEpochMilliseconds(PREVIEW_EPOCH_MILLIS - 3L * DAY_MILLIS), Decimal.parse("10090.00")),
        EquityPoint(Instant.fromEpochMilliseconds(PREVIEW_EPOCH_MILLIS - 2L * DAY_MILLIS), Decimal.parse("10320.00")),
        EquityPoint(Instant.fromEpochMilliseconds(PREVIEW_EPOCH_MILLIS - DAY_MILLIS), Decimal.parse("10436.40")),
    ),
)

/** Deterministic state used by every screen preview; tests states through [AppUiState.copy]. */
internal fun previewState(): AppUiState = AppUiState(
    wallet = previewWallet(),
    portfolio = previewPortfolio(),
    candles = previewCandles(),
    selectedInterval = Interval.ONE_DAY,
    livePrice = previewPriceSnapshot(),
    displayQuote = ValuationQuote(previewPriceSnapshot().price, PREVIEW_INSTANT),
    connected = true,
    hasInternetConnection = true,
    ticker = previewTicker(),
    tickerStale = false,
    selectedSide = OrderSide.BUY,
    selectedOrderType = OrderType.MARKET,
    amountInput = "0.01000000",
    ledger = previewTrades(),
    equitySeries = previewEquitySeries(),
    ytdStats = previewYtdStats(),
    orderBookState = OrderBookState.Ready(previewOrderBook()),
    recentTrades = previewTradeTicks(),
    tradesConnected = true,
)

/** Hosts a screen preview on the app's dark theme and background. */
@Composable
internal fun PreviewScreen(content: @Composable () -> Unit) {
    PaperTradingTheme {
        Surface(color = TradingBackground, modifier = Modifier.fillMaxSize()) {
            content()
        }
    }
}

/** Hosts a bottom-sheet content preview as a sheet docked to the bottom of the screen. */
@Composable
internal fun PreviewBottomSheet(content: @Composable () -> Unit) {
    PaperTradingTheme {
        Box(
            modifier = Modifier.fillMaxSize().background(TradingBackground),
            contentAlignment = Alignment.BottomCenter,
        ) {
            Surface(
                color = TradingSurface,
                shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column {
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .padding(top = 8.dp, bottom = 4.dp)
                            .width(40.dp)
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(SecondaryText.copy(alpha = 0.5f)),
                    )
                    content()
                }
            }
        }
    }
}
