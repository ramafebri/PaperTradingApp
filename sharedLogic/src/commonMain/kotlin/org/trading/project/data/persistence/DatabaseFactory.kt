package org.trading.project.data.persistence

import app.cash.sqldelight.db.SqlDriver

fun createDatabase(driver: SqlDriver): PaperTradingDatabase {
    val decimalAdapter = DecimalAdapter()
    return PaperTradingDatabase(
        driver = driver,
        walletAdapter = Wallet.Adapter(
            usd_balanceAdapter = decimalAdapter,
            btc_balanceAdapter = decimalAdapter,
            remaining_cost_basisAdapter = decimalAdapter,
            realized_pnlAdapter = decimalAdapter,
            reserved_usdAdapter = decimalAdapter,
            reserved_btcAdapter = decimalAdapter,
            reserved_cost_basisAdapter = decimalAdapter,
        ),
        tradeAdapter = Trade.Adapter(
            execution_priceAdapter = decimalAdapter,
            btc_quantityAdapter = decimalAdapter,
            usd_amountAdapter = decimalAdapter,
            fee_usdAdapter = decimalAdapter,
        ),
        candleAdapter = Candle.Adapter(
            open_priceAdapter = decimalAdapter,
            high_priceAdapter = decimalAdapter,
            low_priceAdapter = decimalAdapter,
            close_priceAdapter = decimalAdapter,
            base_asset_volumeAdapter = decimalAdapter,
        ),
        cash_flowAdapter = Cash_flow.Adapter(
            usd_amountAdapter = decimalAdapter,
            btc_amountAdapter = decimalAdapter,
        ),
        equity_pointAdapter = Equity_point.Adapter(
            total_equityAdapter = decimalAdapter,
            usd_totalAdapter = decimalAdapter,
            btc_totalAdapter = decimalAdapter,
            mark_priceAdapter = decimalAdapter,
        ),
        limit_orderAdapter = Limit_order.Adapter(
            limit_priceAdapter = decimalAdapter,
            quantityAdapter = decimalAdapter,
            usd_valueAdapter = decimalAdapter,
            reserved_cost_basisAdapter = decimalAdapter,
            filled_quantityAdapter = decimalAdapter,
        ),
    )
}
