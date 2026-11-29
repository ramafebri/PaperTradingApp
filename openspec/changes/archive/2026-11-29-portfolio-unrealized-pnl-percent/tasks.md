# Implementation Tasks

The percentage is a derived display value; it is covered by `commonTest` and the Android unit test
for the Portfolio text. There is no Compose UI test suite for this change, so the row layout is
checked with the Portfolio previews and a manual Android pass.

## 1. Domain

- [x] 1.1 Add `unrealizedPnlPercent: Decimal?` to `Valuation`, carried by `Live` and `Stale`, `null` on `CashOnly` and `Unavailable`, with a KDoc note on the percent-unit convention and the undefined-breakeven cases.
- [x] 1.2 Add `PortfolioAccounting.unrealizedPnlPercent(unrealizedPnl, totalCostBasis)`: `divide34(unrealizedPnl × 100, totalCostBasis)`, `null` when cost basis is not positive.
- [x] 1.3 Pass the percentage through `PortfolioAccounting.valuation(...)` so the amount and the percentage come from one computation.
- [x] 1.4 Add `TradeMath.displaySignedPercent`: two decimals, `%` suffix, `+` only for a positive value that rounds to non-zero.

## 2. Portfolio screen

- [x] 2.1 Add the optional `secondaryValue` line to `MetricRow`, end-aligned beneath the value, same colour and monospace family, `bodySmall`.
- [x] 2.2 Add `valuationUnrealizedPercent(valuation)` to `ValuationText.kt`, returning `—` when the percentage is null.
- [x] 2.3 Render it beneath the Unrealized PnL amount in `PortfolioPnlCard`, passing the existing `pnlColor(...)`.
- [x] 2.4 Update `previewPortfolio` and the stale Portfolio preview with a coherent percentage.

## 3. Tests

- [x] 3.1 `PortfolioAccountingTest`: gain, loss, reserved basis and quantity, stale parity, zero basis, cash-only and unavailable nulls.
- [x] 3.2 `ValuationTextTest`: signed percentage text, `—` for cash-only, unavailable and missing portfolio.
- [x] 3.3 `TradeMathTest`: rounded positive, negative, zero, and a positive value that rounds to zero.

## 4. Verification

- [x] 4.1 `./gradlew.bat :sharedLogic:testAndroidHostTest :app:testDebugUnitTest`
- [x] 4.2 `./gradlew.bat :app:assembleDebug`
- [x] 4.3 `./gradlew.bat :sharedLogic:compileKotlinIosSimulatorArm64` (compiles only; no iOS UI is touched)
- [ ] 4.4 Manual Android pass: populated, cash-only, stale and unavailable states at 412dp and 360dp.
- [x] 4.5 Confirm the percentage never reaches `ExecutionEligibility` and `canSubmitOrder` is unchanged.
