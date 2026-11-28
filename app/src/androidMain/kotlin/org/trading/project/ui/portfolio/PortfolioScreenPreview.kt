package org.trading.project.ui.portfolio

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import org.trading.project.domain.model.EquitySeries
import org.trading.project.ui.preview.PreviewScreen
import org.trading.project.ui.preview.previewState

@Preview(name = "Portfolio populated", widthDp = 412, heightDp = 1400, showBackground = true)
@Composable
private fun PortfolioScreenPopulatedPreview() {
    PreviewScreen {
        PortfolioScreen(state = previewState(), onTopUpClick = {}, onWithdrawClick = {})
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
