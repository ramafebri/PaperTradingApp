package org.trading.project.session

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import org.trading.project.data.connectivity.IosConnectivityObserver
import org.trading.project.data.market.BinanceLivePriceSource
import org.trading.project.data.market.BinanceAggTradeParser
import org.trading.project.data.market.BinanceOrderBookParser
import org.trading.project.data.market.BinanceOrderBookSource
import org.trading.project.data.market.BinanceRestSource
import org.trading.project.data.market.BinanceTradeStreamSource
import org.trading.project.data.market.BinanceWebSocketParser
import org.trading.project.data.persistence.SqlDelightCandleCacheStore
import org.trading.project.data.persistence.SqlDelightEquitySeriesStore
import org.trading.project.data.persistence.SqlDelightLimitOrderStore
import org.trading.project.data.persistence.SqlDelightWalletStore
import org.trading.project.data.persistence.createDatabase
import org.trading.project.data.persistence.createIosDriver
import org.trading.project.data.repository.MarketDataRepository
import org.trading.project.di.IosWallClock
import org.trading.project.di.createSharedHttpClient
import org.trading.project.di.sharedNetworkJson
import org.trading.project.domain.model.SystemMonotonicClock
import platform.Foundation.NSUUID

fun createIosTradingSession(foreground: MutableStateFlow<Boolean>): TradingSessionStore {
    val database = createDatabase(createIosDriver())
    val walletStore = SqlDelightWalletStore(database)
    val limitOrderStore = SqlDelightLimitOrderStore(database)
    val httpClient = createSharedHttpClient()
    val restSource = BinanceRestSource(httpClient, sharedNetworkJson, IosWallClock)
    lateinit var store: TradingSessionStore
    val eligibility = ExecutionEligibility(
        foreground = { foreground.value },
        connectedSession = { store.state.value.latestPrice?.sessionId },
        latestSnapshot = { store.state.value.latestPrice },
    )
    val limitOrderManager = LimitOrderManager(limitOrderStore, walletStore, eligibility, IosWallClock)
    store = TradingSessionStore(
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Main),
        foreground = foreground,
        walletStore = walletStore,
        marketRepository = MarketDataRepository(restSource, SqlDelightCandleCacheStore(database), IosWallClock),
        livePrices = BinanceLivePriceSource(
            httpClient,
            BinanceWebSocketParser(sharedNetworkJson, SystemMonotonicClock),
            IosWallClock,
            foreground,
        ).prices(),
        tradePrices = BinanceTradeStreamSource(
            httpClient,
            BinanceAggTradeParser(sharedNetworkJson, SystemMonotonicClock),
            IosWallClock,
            foreground,
            BackgroundStreaming(),
        ).trades(),
        tickerSource = restSource,
        executor = OrderExecutor(walletStore, eligibility, IosWallClock),
        clock = IosWallClock,
        orderIdGenerator = { NSUUID().UUIDString },
        equitySeriesStore = SqlDelightEquitySeriesStore(database),
        connectivityObserver = IosConnectivityObserver(),
        orderBookSource = BinanceOrderBookSource(
            httpClient,
            restSource,
            BinanceOrderBookParser(sharedNetworkJson),
            foreground,
        ),
        limitOrderManager = limitOrderManager,
    )
    return store
}
