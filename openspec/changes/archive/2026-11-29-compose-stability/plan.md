# Plan: Compose Stability Diagnostics and Recomposition Skipping

## Overview

Wire the Compose compiler's stability reports into the `app` module, declare the shared model
types it cannot judge from `sharedLogic` in a stability configuration file, and narrow leaf
composables so the compiler can skip subtrees whose inputs did not change. Behavior is unchanged;
only recomposition work and compiler metadata change.

## Current state

- `app` applies `org.jetbrains.kotlin.plugin.compose` (Kotlin 2.4.21, Compose Multiplatform 1.12.2)
  but had no `composeCompiler {}` block: no reports, no metrics, no stability declarations.
- Strong skipping and intrinsic remember are already enabled by default in Kotlin 2.4.21, so this
  change adds diagnostics and trustworthy stability metadata rather than enabling a mode.
- Every screen receives the whole `AppUiState`, which lives in `sharedLogic`. That module is
  compiled without the Compose compiler, so `AppUiState` and the models it reaches arrive unknown
  to the compiler. Without the configuration file, `Wallet` and `Decimal` compile as unstable;
  the models the UI renders are therefore declared stable in `app/compose-stability.conf`.
- Leaf composables also received the whole `AppUiState` even when they read one or two fields, so
  they could not skip when unrelated state changed.

## Implementation

### 1. Diagnostics

`app/build.gradle.kts`:

- `composeCompiler { reportsDestination, metricsDestination }` behind `-PcomposeReports=true`, so
  ordinary builds are untouched. Output stays under `app/build/`, which is gitignored.
- `stabilityConfigurationFiles.add(projectDirectory.file("compose-stability.conf"))`.

`app/compose-stability.conf` lists the shared model types that are immutable by construction:
`Decimal` and the bignum `BigDecimal` it wraps, `kotlin.time.Instant`, and the data models the UI
renders (`Candle`, `TickerStatistics`, `Wallet`, `Portfolio`, `Trade`, `LimitOrder`, `EquityPoint`,
`EquitySeries`, `CashFlow`, `OrderBook`, `OrderBookLevel`, `OrderBookState` and its variants,
`YearToDateStats`). The file header records the exclusions:

- `AppUiState` is not listed. Stable types are compared with `equals()`, so listing it would
  deep-compare candles, ledger, and equity on every price tick while gaining nothing, because the
  instance changes on every tick.
- `PriceSnapshot`, `TradeTick`, `TradeTransition`, and `MarketPrice` are not listed because they
  carry `kotlin.time.TimeMark`.
- `LedgerPage` is not listed because its only content is a `List`, which stays unstable.

### 2. App-local stability and callbacks

- `@Immutable` on the two private carriers that already were immutable snapshots:
  `MarketScreen.ChartData` and `EquityChart.LiveEquityPoint`.
- `PaperTradingApp` hoists `store::dispatch` and the two close callbacks into `remember(store)`.

### 3. Narrow leaf parameters

Root screens keep `AppUiState`; leaves take only the fields they read:

| Composable | New parameters |
| --- | --- |
| `CandleChart` | `candles: List<Candle>`, `interval: Interval` |
| `OrderBookPanel` | `orderBookState: OrderBookState`, `currentPrice: Decimal?` |
| `TotalEquityCard` | `series: EquitySeries`, `currentTotal: Decimal?` |
| `PortfolioBalancesCard` | `wallet: Wallet?` |
| `PortfolioPnlCard` | `portfolio: Portfolio?`, `realizedPnl: Decimal?` |
| `HistoryContent` | `ledger`, `ledgerError`, `ledgerLoading`, `hasMore`, filter, list state, callbacks |
| `AmountInput` | `side`, `orderType`, `value`, `isError` |
| `PriceInput` | `value`, `isError` |
| `TotalInput` | `value` |
| `AvailableBalance` | `side`, `wallet` |
| `TradeActionButton` | `side`, `canSubmitOrder`, `submitting` |
| `OpenOrdersSection` | `openOrders`, `side`, `wallet` |
| `ModifyOrderBottomSheet` | `order`, `currentPrice`, three inputs, `submitting`, `error`, `wallet` |

`TradeScreen.kt` was 582 lines, over the repository limit, so it split along the same boundaries:
`TradeScreen.kt` (root layout), `TradeOrderForm.kt` (side/type selectors and inputs),
`TradeActions.kt` (balance line and submit button), `OpenOrdersSection.kt` (list and empty state).

Derived flags stay in `AppUiState` (`canSubmitOrder`, `canConfirmTopUp`, `canConfirmWithdraw`);
the refactor passes their values down and computes nothing new in Compose.

## Measurement

The stability configuration was verified from compiled bytecode, with the config on and off
(`:app:compileDebugKotlinAndroid --rerun-tasks`), by reading the parameter comparison the compiler
emits:

| Composable parameter | Config off | Config on |
| --- | --- | --- |
| `PortfolioBalancesCard(wallet: Wallet?)` | `Composer.changedInstance` | `Composer.changed` |
| `OrderBookPanel(currentPrice: Decimal?)` | `Composer.changedInstance` | `Composer.changed` |
| `TradeScreen(state: AppUiState)` | `Composer.changedInstance` | `Composer.changedInstance` |

`changedInstance` means the type is unstable and only identity comparison can skip it; `changed`
means the compiler compares with `equals`, which only happens for a stable type. `AppUiState`
stays unstable on purpose, as documented in the config.

Compose compiler report files could not be produced on this toolchain. The plugin options do reach
the compiler — `reportsDestination`, `metricsDestination`, and `stabilityConfigurationPath` were
read back from the compile task's plugin options — but each destination only receives an empty file
named after the module (`PaperTradingApp`), with no `-classes.txt`, `-composables.txt`, or
`module.json`. The same happened for debug and release compilations, and when the destinations were
passed as raw `-P` compiler arguments. Reports are still wired up for toolchains where they work;
on this one, verify stability from bytecode.

Note for the next change: editing `compose-stability.conf` does not reliably invalidate the Kotlin
compile, so verify with `--rerun-tasks`.

## Verification

- `:app:testDebugUnitTest` and `:sharedLogic:testAndroidHostTest` pass; `sharedLogic` is untouched.
- `:app:assembleDebug` passes.
- Manual pass of market, trade, portfolio, history, offline banner, reconnect, and limit-order
  modify; UI matches the existing `screenshots/` captures.

## Risks

- A stability-config entry is a promise. If a listed type gains a `var` or a mutated collection,
  Compose can skip a recomposition it should have taken. Review entries when models change.
- Lists remain unstable; adopting `kotlinx.collections.immutable` is a separate decision.
- Compiler metrics show potential, not measured runtime improvement.
