package org.trading.project

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import org.koin.compose.koinInject
import org.trading.project.session.AppIntent
import org.trading.project.session.TradingSessionStore
import org.trading.project.ui.history.HistoryScreen
import org.trading.project.ui.market.MarketScreen
import org.trading.project.ui.portfolio.PortfolioScreen
import org.trading.project.ui.shared.OfflineBanner
import org.trading.project.ui.theme.PaperTradingTheme
import org.trading.project.ui.topup.TopUpScreen
import org.trading.project.ui.trade.TradeScreen
import org.trading.project.ui.withdraw.WithdrawScreen

private enum class Destination(val label: String) { MARKET("Market"), TRADE("Trade"), PORTFOLIO("Portfolio"), HISTORY("History") }

@Composable
fun PaperTradingApp() {
    val store = koinInject<TradingSessionStore>()
    val application = koinInject<PaperTradingApplication>()
    val state by store.state.collectAsState()
    var destinationName by rememberSaveable { mutableStateOf(Destination.MARKET.name) }
    var showTopUp by rememberSaveable { mutableStateOf(false) }
    var showWithdraw by rememberSaveable { mutableStateOf(false) }
    val destination = Destination.valueOf(destinationName)
    val closeTopUp: () -> Unit = {
        showTopUp = false
        store.dispatch(AppIntent.DismissTopUp)
    }
    val closeWithdraw: () -> Unit = {
        showWithdraw = false
        store.dispatch(AppIntent.DismissWithdraw)
    }
    val lifecycleOwner = LocalLifecycleOwner.current

    LaunchedEffect(store) { store.start() }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> application.setForeground(true)
                Lifecycle.Event.ON_STOP -> application.setForeground(false)
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    PaperTradingTheme {
        RequestNotificationPermission()
        Scaffold(
            bottomBar = {
                NavigationBar {
                    Destination.entries.forEach { item ->
                        NavigationBarItem(
                            selected = destination == item,
                            onClick = {
                                if (item != destination) {
                                    if (showTopUp) closeTopUp()
                                    if (showWithdraw) closeWithdraw()
                                }
                                destinationName = item.name
                            },
                            icon = { Text(item.label.take(1)) },
                            label = { Text(item.label) },
                        )
                    }
                }
            },
        ) { padding ->
            androidx.compose.foundation.layout.Column(modifier = Modifier.padding(padding)) {
                OfflineBanner(isVisible = !state.hasInternetConnection)
                androidx.compose.foundation.layout.Box(modifier = Modifier.weight(1f)) {
                    if (showTopUp) {
                        TopUpScreen(state, store::dispatch, onClose = closeTopUp)
                    } else if (showWithdraw) {
                        WithdrawScreen(state, store::dispatch, onClose = closeWithdraw)
                    } else when (destination) {
                        Destination.MARKET -> MarketScreen(state, store::dispatch) { side ->
                            store.dispatch(AppIntent.SelectSide(side))
                            destinationName = Destination.TRADE.name
                        }
                        Destination.TRADE -> TradeScreen(state, store::dispatch)
                        Destination.PORTFOLIO -> PortfolioScreen(state, onTopUpClick = { showTopUp = true }, onWithdrawClick = { showWithdraw = true })
                        Destination.HISTORY -> HistoryScreen(state, store::dispatch)
                    }
                }
            }
        }
    }
}
