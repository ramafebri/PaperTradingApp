package org.trading.project.session

import org.trading.project.domain.math.TradeMath
import org.trading.project.domain.model.AmountPreset
import org.trading.project.domain.model.Decimal
import org.trading.project.domain.model.OrderSide
import org.trading.project.domain.model.OrderType
import org.trading.project.domain.model.Wallet
import org.trading.project.domain.model.divide34

/** The trade ticket's inputs: side and type selection, amount, price, total, and presets. */
internal class TradeTicketController(
    private val sessionState: SessionState,
    private val fillFeedback: FillFeedback,
) {
    fun selectSide(side: OrderSide) {
        fillFeedback.cancelDismiss()
        sessionState.update {
            it.copy(
                selectedSide = side,
                lastFill = null,
                amountInput = "",
                inputError = null,
                totalInput = "",
                totalInputError = null,
                insufficientBalance = false,
                message = null,
            )
        }
    }

    fun selectOrderType(orderType: OrderType) {
        fillFeedback.cancelDismiss()
        sessionState.update {
            it.copy(
                selectedOrderType = orderType,
                amountInput = "",
                inputError = null,
                priceInput = "",
                priceInputError = null,
                totalInput = "",
                totalInputError = null,
                insufficientBalance = false,
                lastFill = null,
                message = null,
            )
        }
    }

    fun updateAmount(value: String) {
        val state = sessionState.current
        if (state.selectedOrderType == OrderType.LIMIT) {
            updateLimitAmount(value)
            return
        }
        val side = state.selectedSide
        val normalized = if (value.startsWith('.')) "0${value.drop(1)}" else value
        if (!TradeMath.acceptsAmountInput(normalized, side)) return
        val parsed = normalized.takeIf { it.isNotEmpty() }?.let { parseInputAmount(it, side) }
        val balance = state.wallet?.let { if (side == OrderSide.BUY) it.usdBalance else it.btcBalance }
        val error = when {
            normalized.isEmpty() -> null
            parsed == null -> inputErrorMessage(side)
            balance != null && parsed > balance -> "Insufficient ${if (side == OrderSide.BUY) "USD" else "BTC"} balance"
            else -> null
        }
        fillFeedback.cancelDismiss()
        sessionState.update { it.copy(amountInput = normalized, inputError = error, lastFill = null, message = null) }
    }

    private fun updateLimitAmount(value: String) {
        val state = sessionState.current
        val normalized = if (value.startsWith('.')) "0${value.drop(1)}" else value
        if (!TradeMath.acceptsBtcAmountInput(normalized)) return
        val quantity = normalized.takeIf { it.isNotEmpty() }?.let { TradeMath.parseBtcAmount(it) }
        val price = TradeMath.parseAmount(state.priceInput)
        val derivedTotal = if (quantity != null && price != null) TradeMath.limitTotal(quantity, price).toPlainString() else ""

        val isBuy = state.selectedSide == OrderSide.BUY
        val btcBalance = state.wallet?.btcBalance
        val usdBalance = state.wallet?.usdBalance
        val insufficientBalance = when {
            isBuy -> quantity != null && price != null && usdBalance != null && quantity * price > usdBalance
            else -> quantity != null && btcBalance != null && quantity > btcBalance
        }
        fillFeedback.cancelDismiss()
        sessionState.update {
            it.copy(
                amountInput = normalized,
                inputError = null,
                totalInput = derivedTotal,
                totalInputError = null,
                insufficientBalance = insufficientBalance,
                lastFill = null,
                message = null,
            )
        }
    }

    fun updatePrice(value: String) {
        val normalized = normalizeInput(value)
        val parsed = parseOptionalAmount(normalized)
        fillFeedback.cancelDismiss()

        val state = sessionState.current
        val quantity = parseOptionalBtc(state.amountInput)
        val total = parseOptionalAmount(state.totalInput)
        val (newAmount, newTotal) = resolvePriceInputs(state, parsed, quantity, total)
        val insufficientBalance = hasInsufficientBalance(
            side = state.selectedSide,
            quantity = parseOptionalBtc(newAmount),
            price = parsed,
            wallet = state.wallet,
        )
        sessionState.update {
            it.copy(
                priceInput = normalized,
                priceInputError = null,
                amountInput = newAmount,
                totalInput = newTotal,
                insufficientBalance = insufficientBalance,
                lastFill = null,
                message = null,
            )
        }
    }

    fun updateTotal(value: String) {
        val state = sessionState.current
        val normalized = if (value.startsWith('.')) "0${value.drop(1)}" else value
        if (!TradeMath.acceptsUsdAmountInput(normalized)) return
        val total = normalized.takeIf { it.isNotEmpty() }?.let { TradeMath.parseAmount(it) }
        val price = TradeMath.parseAmount(state.priceInput)
        val derivedAmount = if (total != null && price != null) TradeMath.limitQuantity(total, price).toPlainString() else ""

        val isBuy = state.selectedSide == OrderSide.BUY
        val usdBalance = state.wallet?.usdBalance
        val btcBalance = state.wallet?.btcBalance
        val insufficientBalance = when {
            isBuy -> total != null && usdBalance != null && total > usdBalance
            else -> total != null && price != null && btcBalance != null &&
                TradeMath.limitQuantity(total, price) > btcBalance
        }
        fillFeedback.cancelDismiss()
        sessionState.update {
            it.copy(
                totalInput = normalized,
                totalInputError = null,
                amountInput = derivedAmount,
                inputError = null,
                insufficientBalance = insufficientBalance,
                lastFill = null,
                message = null,
            )
        }
    }

    fun applyPreset(preset: AmountPreset) {
        val state = sessionState.current
        val wallet = state.wallet ?: return
        if (state.selectedOrderType == OrderType.LIMIT) {
            applyLimitPreset(state, preset, wallet)
            return
        }
        val amount = TradeMath.preset(state.selectedSide, preset, wallet)
        updateAmount(amount.toPlainString())
    }

    private fun applyLimitPreset(state: AppUiState, preset: AmountPreset, wallet: Wallet) {
        val fraction = divide34(Decimal.fromLong(preset.numerator), Decimal.fromLong(preset.denominator))
        when (state.selectedSide) {
            OrderSide.BUY -> updateTotal(TradeMath.floorToCents(wallet.usdBalance * fraction).toPlainString())
            OrderSide.SELL -> updateLimitAmount(TradeMath.floorToSatoshis(wallet.btcBalance * fraction).toPlainString())
        }
    }

    private fun parseOptionalAmount(value: String): Decimal? =
        value.takeIf { it.isNotEmpty() }?.let { TradeMath.parseAmount(it) }

    private fun parseOptionalBtc(value: String): Decimal? =
        value.takeIf { it.isNotEmpty() }?.let { TradeMath.parseBtcAmount(it) }

    private fun resolvePriceInputs(
        state: AppUiState,
        price: Decimal?,
        quantity: Decimal?,
        total: Decimal?,
    ): Pair<String, String> = when {
        quantity != null && price != null -> state.amountInput to TradeMath.limitTotal(quantity, price).toPlainString()
        total != null && price != null -> TradeMath.limitQuantity(total, price).toPlainString() to state.totalInput
        else -> state.amountInput to state.totalInput
    }
}
