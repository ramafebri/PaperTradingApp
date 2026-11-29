# Proposal: Unrealized PnL Percentage

## Why

The Portfolio screen shows the unrealized PnL as a dollar amount only. The same `+$302.85` reads as a large win on a 3,000 USD position and as noise on a 300,000 USD one, so a trader cannot tell how large the move is relative to what the position cost. The breakeven price is already derived (`Portfolio.averageEntry`) and the unrealized amount is already computed from the same wallet, so the ratio is available without any new market data.

## What Changes

- `Valuation` gains `unrealizedPnlPercent`: unrealized PnL as a percentage of total cost basis, in percent units (`9.46` means 9.46%), unrounded. `Live` and `Stale` carry it; `CashOnly` and `Unavailable` report `null` because breakeven is undefined.
- `PortfolioAccounting.unrealizedPnlPercent(unrealizedPnl, totalCostBasis)` computes `unrealizedPnl / totalCostBasis × 100` through `divide34`. This equals `(price - breakeven) / breakeven`, with `breakeven = totalCostBasis / totalBtc`, but needs one division instead of two and cannot disagree with the amount computed in the same `valuation(...)` call. It returns `null` when cost basis is not positive.
- `TradeMath.displaySignedPercent` formats a percentage with two decimals and a `+` only for a positive value that rounds to non-zero.
- `MetricRow` gains an optional `secondaryValue` line, right-aligned beneath the value in the same colour and monospace family.
- The Android Portfolio PnL card prints `valuationUnrealizedPercent(valuation)` beneath the Unrealized PnL amount, coloured like the amount.

## Out of Scope

- iOS presentation: `iosApp` renders no portfolio PnL.
- Realized PnL percentage, equity/YTD percentage, and per-trade percentages.
- Fees: none are modelled (`feeUsd` is always zero), so breakeven is exactly `averageEntry`.
- Anything that affects execution: the percentage is display-only and never reaches `ExecutionEligibility` or `canSubmitOrder`.
- The Average entry row and its `averageEntry` value.

## Success Criteria

- A wallet holding BTC shows the dollar amount and the percentage beneath it, both in the gain/loss colour.
- A cash-only wallet shows `$0.00` with `—` beneath it; an unavailable valuation shows `Unavailable` with `—`.
- BTC reserved by open limit orders, and its reserved cost basis, are included exactly as they are for the unrealized amount.
- Unit tests cover gain, loss, reserved basis, stale parity, and the null cases; `:app:assembleDebug` passes.
