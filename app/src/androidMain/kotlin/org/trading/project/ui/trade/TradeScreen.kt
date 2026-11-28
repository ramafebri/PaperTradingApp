package org.trading.project.ui.trade

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.trading.project.domain.math.TradeMath
import org.trading.project.domain.model.OrderSide
import org.trading.project.domain.model.OrderType
import org.trading.project.session.AppIntent
import org.trading.project.session.AppUiState
import org.trading.project.ui.shared.OrderBookPanel
import org.trading.project.ui.shared.StatusBanner
import org.trading.project.ui.theme.BuyGreen
import org.trading.project.ui.theme.SellRed
import org.trading.project.ui.theme.TradingSurface

@Composable
fun TradeScreen(state: AppUiState, dispatch: (AppIntent) -> Unit) {
    DisposableEffect(Unit) {
        onDispose { dispatch(AppIntent.DismissTradeFeedback) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
    ) {
        Text("BTC/USD", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(10.dp))
        Row(modifier = Modifier
            .fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .weight(0.6f)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                BuySellToggle(
                    selectedSide = state.selectedSide,
                    onSideSelected = { dispatch(AppIntent.SelectSide(it)) },
                )
                OrderTypeSelector(
                    selectedOrderType = state.selectedOrderType,
                    onOrderTypeSelected = { dispatch(AppIntent.SelectOrderType(it)) },
                )
                if (state.selectedOrderType == OrderType.LIMIT) {
                    PriceInput(
                        value = state.priceInput,
                        isError = state.priceInputError != null,
                        onPriceChanged = { dispatch(AppIntent.PriceChanged(it)) },
                    )
                }
                AmountInput(
                    side = state.selectedSide,
                    orderType = state.selectedOrderType,
                    value = state.amountInput,
                    isError = state.inputError != null,
                    onAmountChanged = { dispatch(AppIntent.AmountChanged(it)) },
                )
                if (state.selectedOrderType == OrderType.LIMIT) {
                    TotalInput(
                        value = state.totalInput,
                        onTotalChanged = { dispatch(AppIntent.TotalChanged(it)) },
                    )
                }
                PercentageButtons(
                    onPresetSelected = { dispatch(AppIntent.ApplyPreset(it)) },
                )
                AvailableBalance(side = state.selectedSide, wallet = state.wallet)
                TradeActionButton(
                    side = state.selectedSide,
                    canSubmitOrder = state.canSubmitOrder,
                    submitting = state.submitting,
                    onSubmit = { dispatch(AppIntent.SubmitOrder) },
                )

                Row(modifier = Modifier.height(50.dp)) {
                    state.lastFill?.let {
                        StatusBanner(
                            "${it.side.name} filled: ${TradeMath.displayBtc(it.btcQuantity)} BTC at ${TradeMath.displayUsdAmount(it.executionPrice)}",
                            BuyGreen,
                        )
                    }
                }
            }
            OrderBookPanel(
                orderBookState = state.orderBookState,
                currentPrice = state.latestPrice?.price,
                depth = TRADE_ORDER_BOOK_DEPTH,
                midPriceColor = if (state.selectedSide == OrderSide.BUY) SellRed else BuyGreen,
                modifier = Modifier
                    .weight(0.4f)
                    .padding(end = 16.dp, top = 8.dp),
            )
        }

        HorizontalDivider(color = TradingSurface, thickness = 3.dp)
        OpenOrdersSection(
            openOrders = state.openOrders,
            side = state.selectedSide,
            wallet = state.wallet,
            dispatch = dispatch,
        )
    }

    state.modifyOrderId?.let { orderId ->
        state.openOrders.find { it.localOrderId == orderId }?.let { order ->
            ModifyOrderBottomSheet(
                order = order,
                currentPrice = state.latestPrice?.price,
                priceInput = state.modifyPriceInput,
                quantityInput = state.modifyQuantityInput,
                totalInput = state.modifyTotalInput,
                submitting = state.modifySubmitting,
                error = state.modifyError,
                wallet = state.wallet,
                dispatch = dispatch,
            )
        }
    }
}

private const val TRADE_ORDER_BOOK_DEPTH = 10
