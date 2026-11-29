package org.trading.project.ui.portfolio

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import org.trading.project.domain.model.Decimal
import org.trading.project.domain.model.EquitySeries
import org.trading.project.domain.model.Valuation
import org.trading.project.ui.preview.PREVIEW_INSTANT
import org.trading.project.ui.preview.PreviewScreen
import org.trading.project.ui.preview.previewPortfolio
import org.trading.project.ui.preview.previewState
import org.trading.project.ui.preview.previewWallet

@Preview(name = "Portfolio populated", widthDp = 412, heightDp = 1400, showBackground = true)
@Composable
private fun PortfolioScreenPopulatedPreview() {
    PreviewScreen {
        PortfolioScreen(state = previewState(), onTopUpClick = {}, onWithdrawClick = {})
    }
}

@Preview(name = "Portfolio stale valuation", widthDp = 412, heightDp = 1400, showBackground = true)
@Composable
private fun PortfolioScreenStalePreview() {
    PreviewScreen {
        PortfolioScreen(
            state = previewState().copy(
                livePrice = null,
                portfolio = previewPortfolio(
                    Valuation.Stale(
                        total = Decimal.parse("10436.40"),
                        unrealizedPnl = Decimal.parse("302.85"),
                        unrealizedPnlPercent = Decimal.parse("9.46"),
                        asOf = PREVIEW_INSTANT,
                    ),
                ),
            ),
            onTopUpClick = {},
            onWithdrawClick = {},
        )
    }
}

@Preview(name = "Portfolio cash only", widthDp = 412, heightDp = 1400, showBackground = true)
@Composable
private fun PortfolioScreenCashOnlyPreview() {
    PreviewScreen {
        PortfolioScreen(
            state = previewState().copy(
                wallet = previewWallet(btcBalance = "0"),
                livePrice = null,
                displayQuote = null,
                portfolio = previewPortfolio(Valuation.CashOnly(Decimal.parse("10000.00"))),
            ),
            onTopUpClick = {},
            onWithdrawClick = {},
        )
    }
}

@Preview(name = "Portfolio valuation unavailable", widthDp = 412, heightDp = 1400, showBackground = true)
@Composable
private fun PortfolioScreenUnavailablePreview() {
    PreviewScreen {
        PortfolioScreen(
            state = previewState().copy(
                livePrice = null,
                displayQuote = null,
                portfolio = previewPortfolio(Valuation.Unavailable),
            ),
            onTopUpClick = {},
            onWithdrawClick = {},
        )
    }
}

@Preview(name = "Portfolio empty", widthDp = 412, heightDp = 915, showBackground = true)
@Composable
private fun PortfolioScreenEmptyPreview() {
    PreviewScreen {
        PortfolioScreen(
            state = previewState().copy(
                wallet = null,
                portfolio = null,
                ytdStats = null,
                equitySeries = EquitySeries.Empty,
            ),
            onTopUpClick = {},
            onWithdrawClick = {},
        )
    }
}
