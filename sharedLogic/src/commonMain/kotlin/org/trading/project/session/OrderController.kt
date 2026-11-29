package org.trading.project.session

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.trading.project.domain.math.TradeMath
import org.trading.project.domain.model.AmountPreset
import org.trading.project.domain.model.AmountUnit
import org.trading.project.domain.model.Decimal
import org.trading.project.domain.model.LimitOrderRequest
import org.trading.project.domain.model.OrderRequest
import org.trading.project.domain.model.OrderSide
import org.trading.project.domain.model.OrderType
import org.trading.project.domain.model.divide34

/** Order submission, cancellation, and the limit-order modify flow. */
internal class OrderController(
    private val scope: CoroutineScope,
    private val sessionState: SessionState,
    private val fillFeedback: FillFeedback,
    private val executor: OrderExecutor,
    private val limitOrderManager: LimitOrderManager,
    private val orderIdGenerator: () -> String,
) {
    fun submitOrder() {
        if (sessionState.current.selectedOrderType == OrderType.LIMIT) {
            submitLimitOrder()
        } else {
            submitMarketOrder()
        }
    }

    private fun submitMarketOrder() {
        val state = sessionState.current
        if (state.submitting) return
        val amount = parseInputAmount(state.amountInput, state.selectedSide) ?: return
        val unit = when (state.selectedSide) {
            OrderSide.BUY -> AmountUnit.USD
            OrderSide.SELL -> AmountUnit.BTC
        }
        val request = OrderRequest(orderIdGenerator(), state.selectedSide, amount, unit)
        sessionState.update { it.copy(submitting = true, message = null) }
        scope.launch {
            executor.execute(request)
                .onSuccess { trade ->
                    sessionState.update {
                        it.copy(
                            submitting = false,
                            lastFill = trade,
                            amountInput = "",
                            ledger = listOf(trade) + it.ledger,
                        )
                    }
                    fillFeedback.scheduleDismiss()
                }
                .onFailure { error -> sessionState.update { it.copy(submitting = false, message = userMessage(error)) } }
        }
    }

    private fun submitLimitOrder() {
        val state = sessionState.current
        if (state.submitting) return
        val price = TradeMath.parseAmount(state.priceInput) ?: return
        val quantity = TradeMath.parseBtcAmount(state.amountInput) ?: return
        val request = LimitOrderRequest(orderIdGenerator(), state.selectedSide, price, quantity)
        sessionState.update { it.copy(submitting = true, message = null) }
        scope.launch {
            limitOrderManager.place(request)
                .onSuccess {
                    sessionState.update {
                        it.copy(
                            submitting = false,
                            amountInput = "",
                            priceInput = "",
                            totalInput = "",
                            insufficientBalance = false,
                            message = "",
                        )
                    }
                }
                .onFailure { error -> sessionState.update { it.copy(submitting = false, message = userMessage(error)) } }
        }
    }

    fun cancelLimitOrder(localOrderId: String) {
        scope.launch {
            limitOrderManager.cancel(localOrderId)
                .onFailure { error -> sessionState.update { it.copy(message = userMessage(error)) } }
        }
    }

    fun cancelAllLimitOrders() {
        scope.launch {
            limitOrderManager.cancelAll()
                .onFailure { error -> sessionState.update { it.copy(message = userMessage(error)) } }
        }
    }

    fun openModifyOrder(localOrderId: String) {
        val order = sessionState.current.openOrders.find { it.localOrderId == localOrderId } ?: return
        sessionState.update {
            it.copy(
                modifyOrderId = localOrderId,
                modifyPriceInput = order.limitPrice.toPlainString(),
                modifyQuantityInput = order.quantity.toPlainString(),
                // The USD input filter accepts at most 2 decimals, while usdValue is the
                // unrounded price × quantity. Seeding the raw product would make every
                // edit (including backspace) fail validation and leave the field frozen.
                modifyTotalInput = TradeMath.displayUsd(order.usdValue),
                modifySubmitting = false,
                modifyError = null,
            )
        }
    }

    fun dismissModifyOrder() {
        sessionState.update {
            it.copy(
                modifyOrderId = null,
                modifyPriceInput = "",
                modifyQuantityInput = "",
                modifyTotalInput = "",
                modifySubmitting = false,
                modifyError = null,
            )
        }
    }

    fun updateModifyPrice(value: String) {
        val normalized = if (value.startsWith('.')) "0${value.drop(1)}" else value
        val parsed = normalized.takeIf { it.isNotEmpty() }?.let { TradeMath.parseAmount(it) }
        val state = sessionState.current
        val quantity = state.modifyQuantityInput.takeIf { it.isNotEmpty() }?.let { TradeMath.parseBtcAmount(it) }
        val newTotal = if (quantity != null && parsed != null) TradeMath.limitTotal(quantity, parsed).toPlainString() else state.modifyTotalInput
        sessionState.update {
            it.copy(
                modifyPriceInput = normalized,
                modifyTotalInput = newTotal,
                modifyError = null,
            )
        }
    }

    fun updateModifyQuantity(value: String) {
        val normalized = if (value.startsWith('.')) "0${value.drop(1)}" else value
        if (!TradeMath.acceptsBtcAmountInput(normalized)) return
        val parsed = normalized.takeIf { it.isNotEmpty() }?.let { TradeMath.parseBtcAmount(it) }
        val state = sessionState.current
        val price = state.modifyPriceInput.takeIf { it.isNotEmpty() }?.let { TradeMath.parseAmount(it) }
        val newTotal = if (parsed != null && price != null) TradeMath.limitTotal(parsed, price).toPlainString() else state.modifyTotalInput
        sessionState.update {
            it.copy(
                modifyQuantityInput = normalized,
                modifyTotalInput = newTotal,
                modifyError = null,
            )
        }
    }

    fun updateModifyTotal(value: String) {
        val normalized = if (value.startsWith('.')) "0${value.drop(1)}" else value
        if (!TradeMath.acceptsUsdAmountInput(normalized)) return
        val parsed = normalized.takeIf { it.isNotEmpty() }?.let { TradeMath.parseAmount(it) }
        val state = sessionState.current
        val price = state.modifyPriceInput.takeIf { it.isNotEmpty() }?.let { TradeMath.parseAmount(it) }
        val newQuantity = if (parsed != null && price != null) TradeMath.limitQuantity(parsed, price).toPlainString() else state.modifyQuantityInput
        sessionState.update {
            it.copy(
                modifyTotalInput = normalized,
                modifyQuantityInput = newQuantity,
                modifyError = null,
            )
        }
    }

    fun applyModifyPreset(preset: AmountPreset) {
        val state = sessionState.current
        val wallet = state.wallet ?: return
        val order = state.openOrders.find { it.localOrderId == state.modifyOrderId } ?: return
        val fraction = divide34(Decimal.fromLong(preset.numerator), Decimal.fromLong(preset.denominator))
        when (order.side) {
            OrderSide.BUY -> {
                val total = TradeMath.floorToCents(wallet.usdBalance * fraction)
                updateModifyTotal(total.toPlainString())
            }
            OrderSide.SELL -> {
                val quantity = TradeMath.floorToSatoshis(wallet.btcBalance * fraction)
                updateModifyQuantity(quantity.toPlainString())
            }
        }
    }

    fun confirmModifyOrder() {
        val state = sessionState.current
        if (state.modifySubmitting) return
        val orderId = state.modifyOrderId ?: return
        val order = state.openOrders.find { it.localOrderId == orderId } ?: return
        val price = TradeMath.parseAmount(state.modifyPriceInput) ?: return
        val quantity = TradeMath.parseBtcAmount(state.modifyQuantityInput) ?: return
        sessionState.update { it.copy(modifySubmitting = true, modifyError = null) }
        scope.launch {
            limitOrderManager.cancel(orderId)
                .onSuccess {
                    val request = LimitOrderRequest(orderIdGenerator(), order.side, price, quantity)
                    limitOrderManager.place(request)
                        .onSuccess {
                            sessionState.update {
                                it.copy(
                                    modifyOrderId = null,
                                    modifyPriceInput = "",
                                    modifyQuantityInput = "",
                                    modifyTotalInput = "",
                                    modifySubmitting = false,
                                    modifyError = null,
                                )
                            }
                        }
                        .onFailure { error ->
                            sessionState.update { it.copy(modifySubmitting = false, modifyError = userMessage(error)) }
                        }
                }
                .onFailure { error ->
                    sessionState.update { it.copy(modifySubmitting = false, modifyError = userMessage(error)) }
                }
        }
    }
}
