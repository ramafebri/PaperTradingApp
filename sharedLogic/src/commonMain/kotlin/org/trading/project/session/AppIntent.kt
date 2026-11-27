package org.trading.project.session

import org.trading.project.domain.model.AmountPreset
import org.trading.project.domain.model.Interval
import org.trading.project.domain.model.OrderSide
import org.trading.project.domain.model.OrderType

sealed interface AppIntent {
    data class SelectInterval(val interval: Interval) : AppIntent
    data class SelectSide(val side: OrderSide) : AppIntent
    data class SelectOrderType(val orderType: OrderType) : AppIntent
    data class AmountChanged(val value: String) : AppIntent
    data class PriceChanged(val value: String) : AppIntent
    data class TotalChanged(val value: String) : AppIntent
    data class ApplyPreset(val preset: AmountPreset) : AppIntent
    data object SubmitOrder : AppIntent
    data object RetryChart : AppIntent
    data object LoadMoreLedger : AppIntent
    data object DismissMessage : AppIntent
    data object DismissTradeFeedback : AppIntent
    data class TopUpAmountChanged(val value: String) : AppIntent
    data object ConfirmTopUp : AppIntent
    data object DismissTopUp : AppIntent
    data class WithdrawAmountChanged(val value: String) : AppIntent
    data object ConfirmWithdraw : AppIntent
    data object DismissWithdraw : AppIntent
    data class CancelLimitOrder(val localOrderId: String) : AppIntent
    data object CancelAllLimitOrders : AppIntent
    data class ModifyLimitOrder(val localOrderId: String) : AppIntent
    data class ModifyPriceChanged(val value: String) : AppIntent
    data class ModifyQuantityChanged(val value: String) : AppIntent
    data class ModifyTotalChanged(val value: String) : AppIntent
    data class ModifyApplyPreset(val preset: AmountPreset) : AppIntent
    data object ConfirmModifyOrder : AppIntent
    data object DismissModifyOrder : AppIntent
}
