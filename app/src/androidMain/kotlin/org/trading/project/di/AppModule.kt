package org.trading.project.di

import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import org.koin.android.ext.koin.androidContext
import org.koin.dsl.module
import org.trading.project.PaperTradingApplication
import org.trading.project.data.connectivity.AndroidConnectivityObserver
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
import org.trading.project.data.persistence.createAndroidDriver
import org.trading.project.data.persistence.createDatabase
import org.trading.project.data.repository.MarketDataRepository
import org.trading.project.domain.model.MonotonicClock
import org.trading.project.domain.model.SystemMonotonicClock
import org.trading.project.domain.port.CandleCacheStore
import org.trading.project.domain.port.CandleRemoteSource
import org.trading.project.domain.port.ConnectivityObserver
import org.trading.project.domain.port.EquitySeriesStore
import org.trading.project.domain.port.LimitOrderStore
import org.trading.project.domain.port.OrderBookSource
import org.trading.project.domain.port.TickerRemoteSource
import org.trading.project.domain.port.WallClock
import org.trading.project.domain.port.WalletStore
import org.trading.project.session.BackgroundStreaming
import org.trading.project.session.ExecutionEligibility
import org.trading.project.session.LimitOrderManager
import org.trading.project.session.OrderExecutor
import org.trading.project.session.TradingSessionStore

fun appModule(application: PaperTradingApplication) = module {
    single { application }
    single<Flow<Boolean>> { application.foreground }
    single { BackgroundStreaming() }
    single { createHttpClient(androidContext()) }
    single<WallClock> { SystemWallClock }
    single<MonotonicClock> { SystemMonotonicClock }
    single { createDatabase(createAndroidDriver(androidContext())) }
    single<WalletStore> { SqlDelightWalletStore(get()) }
    single<EquitySeriesStore> { SqlDelightEquitySeriesStore(get()) }
    single<CandleCacheStore> { SqlDelightCandleCacheStore(get()) }
    single<LimitOrderStore> { SqlDelightLimitOrderStore(get()) }
    single { BinanceRestSource(get(), networkJson, get()) }
    single<CandleRemoteSource> { get<BinanceRestSource>() }
    single<TickerRemoteSource> { get<BinanceRestSource>() }
    single { MarketDataRepository(get(), get(), get()) }
    single { BinanceWebSocketParser(networkJson, get()) }
    single { BinanceLivePriceSource(get(), get(), get(), get()) }
    single { BinanceAggTradeParser(networkJson, get()) }
    single { BinanceTradeStreamSource(get(), get(), get(), get(), get()) }
    single { BinanceOrderBookParser(networkJson) }
    single<OrderBookSource> { BinanceOrderBookSource(get(), get(), get(), get()) }
    single<ConnectivityObserver> { AndroidConnectivityObserver(androidContext()) }
    single {
        val store = inject<TradingSessionStore>()
        ExecutionEligibility(
            foreground = { store.value.state.value.foreground },
            connectedSession = { store.value.state.value.latestPrice?.sessionId },
            latestSnapshot = { store.value.state.value.latestPrice },
        )
    }
    single { OrderExecutor(get(), get(), get()) }
    single { LimitOrderManager(get(), get(), get(), get()) }
    single {
        TradingSessionStore(
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
            foreground = application.foreground,
            walletStore = get(),
            marketRepository = get(),
            livePrices = get<BinanceLivePriceSource>().prices(),
            tradePrices = get<BinanceTradeStreamSource>().trades(),
            tickerSource = get(),
            executor = get(),
            clock = get(),
            orderIdGenerator = { UUID.randomUUID().toString() },
            equitySeriesStore = get(),
            connectivityObserver = get(),
            orderBookSource = get(),
            limitOrderManager = get(),
        )
    }
}
