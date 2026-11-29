package org.trading.project.ui.portfolio

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.trading.project.domain.math.TradeMath
import org.trading.project.domain.math.YearToDateStats
import org.trading.project.domain.model.Decimal
import org.trading.project.domain.model.Portfolio
import org.trading.project.domain.model.Wallet
import org.trading.project.session.AppUiState
import org.trading.project.ui.shared.MetricRow
import org.trading.project.ui.shared.StatusBanner
import org.trading.project.ui.shared.TradingCard
import org.trading.project.ui.theme.BuyGreen
import org.trading.project.ui.theme.SecondaryText
import org.trading.project.ui.theme.SellRed

@Composable
fun PortfolioScreen(state: AppUiState, onTopUpClick: () -> Unit, onWithdrawClick: () -> Unit) {
    val portfolio = state.portfolio
    val valuation = portfolio?.valuation
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        PortfolioHeader(onTopUpClick = onTopUpClick, onWithdrawClick = onWithdrawClick)
        Text("Total Equity", color = SecondaryText)
        Text(
            valuationHeadline(valuation),
            style = MaterialTheme.typography.headlineLarge,
        )
        valuationCaption(valuation)?.let { StatusBanner(it) }
        TotalEquityCard(
            series = state.equitySeries,
            valuation = valuation,
        )
        PortfolioBalancesCard(wallet = state.wallet)
        PortfolioPnlCard(portfolio = portfolio, realizedPnl = state.wallet?.realizedPnl)
        state.ytdStats?.let { stats ->
            YearToDateSection(stats)
        }
    }
}

@Composable
private fun PortfolioHeader(onTopUpClick: () -> Unit, onWithdrawClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text("Portfolio", style = MaterialTheme.typography.titleLarge)
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onTopUpClick) {
                Text("+ Top Up", style = MaterialTheme.typography.titleMedium)
            }
            TextButton(onClick = onWithdrawClick) {
                Text("− Withdraw", style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

@Composable
private fun PortfolioBalancesCard(wallet: Wallet?) {
    TradingCard {
        MetricRow("USD balance", wallet?.usdBalance?.let(TradeMath::displayUsdAmount) ?: "—")
        MetricRow("BTC balance", wallet?.btcBalance?.let(TradeMath::displayBtc) ?: "—")
        if (wallet != null && (!wallet.reservedUsd.isZero() || !wallet.reservedBtc.isZero())) {
            MetricRow("Reserved USD", TradeMath.displayUsdAmount(wallet.reservedUsd))
            MetricRow("Reserved BTC", TradeMath.displayBtc(wallet.reservedBtc))
        }
    }
}

@Composable
private fun PortfolioPnlCard(portfolio: Portfolio?, realizedPnl: Decimal?) {
    TradingCard {
        MetricRow("Average entry", portfolio?.averageEntry?.let { TradeMath.displayUsdAmount(it) } ?: "—")
        MetricRow(
            "Realized PnL",
            realizedPnl?.let { TradeMath.displaySignedUsdAmount(it) } ?: "—",
            pnlColor(realizedPnl?.isNegative()),
        )
        MetricRow(
            "Unrealized PnL",
            valuationUnrealized(portfolio?.valuation),
            pnlColor(portfolio?.valuation?.unrealizedPnl?.isNegative()),
            secondaryValue = valuationUnrealizedPercent(portfolio?.valuation),
        )
    }
}

@Composable
private fun YearToDateSection(stats: YearToDateStats) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            Text("Year to Date", style = MaterialTheme.typography.titleMedium, color = BuyGreen)
        }
        TradingCard {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Win Rate", style = MaterialTheme.typography.bodyMedium, color = SecondaryText)
                    Text(
                        stats.winRatePercent?.let { "${it.toPlainString()}%" } ?: "—",
                        style = MaterialTheme.typography.headlineMedium,
                        color = BuyGreen,
                        fontWeight = FontWeight.Bold,
                    )
                }
                WinLossGauge(stats = stats, modifier = Modifier.padding(top = 8.dp))
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Max),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            TradingCard(modifier = Modifier.weight(1f).fillMaxHeight()) {
                Text("Total Transaction Value", style = MaterialTheme.typography.bodyMedium, color = SecondaryText)
                Text(TradeMath.displayUsdAmount(stats.totalVolumeUsd), style = MaterialTheme.typography.titleMedium)
            }
            TradingCard(modifier = Modifier.weight(1f).fillMaxHeight()) {
                Text("Total Order", style = MaterialTheme.typography.bodyMedium, color = SecondaryText)
                Text("${stats.totalOrders}", style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

@Composable
private fun WinLossGauge(stats: YearToDateStats, modifier: Modifier = Modifier) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(contentAlignment = Alignment.Center) {
            WinLossArcs(wins = stats.wins, losses = stats.losses, modifier = Modifier.size(width = 120.dp, height = 60.dp))
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(top = 16.dp)) {
                Text("${stats.closedTrades}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text("Trades", style = MaterialTheme.typography.bodySmall, color = SecondaryText)
            }
        }
        Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.width(120.dp).padding(top = 8.dp)) {
            Text("${stats.wins} Wins", style = MaterialTheme.typography.bodySmall, color = BuyGreen)
            Text("${stats.losses} Losses", style = MaterialTheme.typography.bodySmall, color = SellRed)
        }
    }
}

@Composable
private fun WinLossArcs(wins: Int, losses: Int, modifier: Modifier = Modifier) {
    val trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.15f)
    Canvas(modifier = modifier) {
        val strokeWidth = 10.dp.toPx()
        val arcSize = Size(size.width - strokeWidth, (size.width - strokeWidth))
        val topLeft = Offset(strokeWidth / 2, size.height - arcSize.height / 2)
        val style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
        drawArc(trackColor, startAngle = 180f, sweepAngle = 180f, useCenter = false, topLeft = topLeft, size = arcSize, style = style)
        val closed = wins + losses
        if (closed > 0) {
            val winSweep = 180f * wins / closed
            if (winSweep > 0f) {
                drawArc(BuyGreen, startAngle = 180f, sweepAngle = winSweep, useCenter = false, topLeft = topLeft, size = arcSize, style = style)
            }
            val lossSweep = 180f - winSweep
            if (lossSweep > 0f) {
                drawArc(SellRed, startAngle = 180f + winSweep, sweepAngle = lossSweep, useCenter = false, topLeft = topLeft, size = arcSize, style = style)
            }
        }
    }
}

@Composable
private fun pnlColor(negative: Boolean?) = when (negative) {
    true -> SellRed
    false -> BuyGreen
    null -> MaterialTheme.colorScheme.onSurface
}
