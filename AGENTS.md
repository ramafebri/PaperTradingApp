# AGENTS.md

Guidance for AI agents and contributors working in this repository. Read this before changing code. Product intent and change specs live in `openspec/project.md` and `openspec/changes/`; this file covers how to build, test, and modify the code safely.

## Project at a glance

PaperTradingApp is a BTC/USD paper-trading simulator. It uses public Binance market data and a fully local, persistent trading engine. It must never place a real order or require Binance credentials.

- `sharedLogic/`: Kotlin Multiplatform module (Android + iOS). Owns all domain rules, market-data handling, persistence, and application state.
- `app/`: Android application. Compose UI, Koin wiring, foreground service, Firebase Analytics and Crashlytics. Navigation is a single-activity `Destination` enum with `rememberSaveable`; `navigation3` is declared in the catalog but not used yet.
- `app/google-services.json`: Firebase client config; its `package_name` must match `org.trading.project`. Committed on purpose — the Google services plugin fails the build without it.
- `iosApp/`: read-only SwiftUI shell. Observes the exported `SharedLogic` framework for the live price and balances and toggles foreground; it has no trading UI and dispatches no intents.
- `openspec/`: product decisions, change proposals, designs, and specs.
- `gradle/libs.versions.toml`: single source of truth for dependency and plugin versions.

## What the app does

`README.md` holds the product walkthrough and feature matrix; `openspec/` holds the decisions and specs behind each feature. This is the current product surface.

- **Market**: live BTC/USD price from the kline WebSocket, display-only 24-hour statistics, live order-book depth, an aggregate-trade tape, and a candlestick chart with a base-asset volume pane over six intervals (`1m`, `15m`, `1h`, `1d`, `1w`, `1M`). Cached candles remain visible offline.
- **Trade**: buy or sell a market or limit order. USD, BTC, and total inputs derive from each other, with 25%/50%/Max presets on entry (the modify sheet also offers 75%) and inline validation. Market orders fill at the captured live tick; limit orders reserve funds and fill when a fresh aggregate trade crosses the limit, at the limit price. Fees and slippage are zero in the current model. Open limit orders can be modified, cancelled individually, or cancelled together.
- **Portfolio**: one derived valuation plus balances, reserved funds, average entry, realized and unrealized PnL, a year-to-date equity curve, and YTD order/volume/win-rate statistics.
- **History**: a paginated, side-filterable view of the append-only trade ledger.
- **Cash management**: simulated USD top-ups and withdrawals, stored as idempotent cash-flow rows and included when the equity curve rebuilds. No payment rail, no real money.
- **Background fill**: on Android, the foreground service keeps the aggregate-trade stream and limit-order matching alive while the app is not visible, and posts one notification per fill it makes off-screen. Manual orders still require a foreground app, a connected session, and a fresh live tick.
- **iOS**: read-only price and balance display; trading is Android-only today.

## Non-negotiable rules

These are correctness and safety requirements, not style preferences.

1. **Never add real trading.** No API keys, no authentication secrets, no order-submission endpoints. Only public Binance market-data endpoints are allowed.
2. **Quote currency is USD in the UI.** Binance serves `BTCUSDT`; never surface `USDT` as the wallet currency.
3. **Only a fresh live WebSocket price may authorize an order.** Cached REST prices, cached candles, and the last WebSocket price after disconnect must never make `canSubmitOrder` true. Freshness is evaluated in `ExecutionEligibility` (10-second threshold) with a monotonic clock.
4. **All money, quantities, prices, and PnL use `Decimal`.** Never use `Double`, `Float`, `REAL`, `NUMERIC`, or SQL arithmetic for financial values. Convert through `org.trading.project.domain.model.Decimal`; divisions go through `divide34` (34 significant digits, `TOWARDS_ZERO`).
5. **Wallet mutations and their ledger entries are atomic.** Commit them in one SQLDelight transaction. The trade ledger is append-only.
6. **Business logic stays in `sharedLogic`.** Compose and SwiftUI must not calculate fills, choose execution prices, mutate balances, or duplicate accounting rules.
7. **Treat external market data as untrusted.** Validate structure, numeric values, timestamps, and candle ordering at the data boundary.
8. **No wallet reset.** The single wallet starts with 10,000 USD and 0 BTC and persists across launches. Simulated top-ups and withdrawals are recorded cash flows, never a reset, and never contact a payment or exchange service.
9. **Telemetry never carries financial values.** Balances, orders, quantities, prices, PnL, and ledger rows must not reach an Analytics event, a Crashlytics custom key, a log line, a breadcrumb, or a non-fatal report. Diagnostics describe failures, not the money involved.

## Repository map

| Path | Purpose |
| --- | --- |
| `sharedLogic/src/commonMain/kotlin/org/trading/project/domain/` | Models, exact-decimal math, portfolio accounting, ports. No frameworks. |
| `sharedLogic/src/commonMain/kotlin/org/trading/project/data/` | Binance REST/WebSocket clients and parsers, repositories, SQLDelight stores. |
| `sharedLogic/src/commonMain/kotlin/org/trading/project/session/` | `TradingSessionStore` (routing, `start()`, state exposure) and its `internal` collaborators — `SessionState`, `FillFeedback`, `TradeTicketController`, `OrderController`, `WalletController`, `ChartController`, `LiveMarketFeed`, `SessionSignals`, `BackgroundStreaming` — plus intents, UI state, executor, limit-order manager, eligibility. |
| `sharedLogic/src/commonMain/sqldelight/` | `.sq` schema and versioned `.sqm` migrations. |
| `sharedLogic/src/androidMain/`, `iosMain/` | Platform drivers, clocks, connectivity, networking engines, iOS session adapter. |
| `sharedLogic/src/commonTest/` | Pure unit tests for math, parsing, validation, state. |
| `sharedLogic/src/androidHostTest/` | Integration tests using the real SQLite schema and stores; only network, clock, and foreground signals are faked. |
| `sharedLogic/src/iosTest/` | iOS driver test; requires macOS/Xcode. |
| `app/src/androidMain/` | Compose screens, theme, Koin `AppModule`, `MainActivity`, foreground service. |
| `app/src/androidMain/.../service/` | Foreground trade-stream service, per-fill notifications, service start gating. |
| `app/src/androidUnitTest/` | Robolectric tests, including the Koin wiring test. |
| `iosApp/iosApp/` | SwiftUI views and `TradingSessionModel`. |

## Build, test, and verify

Use the Gradle wrapper. On Windows use `.\gradlew.bat`; on macOS/Linux use `./gradlew`.

```bash
# Android debug build
./gradlew :app:assembleDebug

# Shared logic tests (commonTest + androidHostTest integration suites)
./gradlew :sharedLogic:testAndroidHostTest

# Android app unit/Robolectric tests
./gradlew :app:testDebugUnitTest

# Both test suites
./gradlew :sharedLogic:testAndroidHostTest :app:testDebugUnitTest
```

Quality checks are **report-only** today; they do not fail the build.

```bash
./gradlew detekt
./gradlew :app:lintDebug
./gradlew koverHtmlReport
```

Reports land in `<module>/build/reports/` (`detekt`, `lint-results-debug.*`, `kover`).

Compose compiler stability diagnostics are opt-in:

```bash
./gradlew :app:compileDebugKotlinAndroid -PcomposeReports=true
```

Reports land in `app/build/reports/compose/` and metrics in `app/build/metrics/compose/`; both are build output and are never committed.

On the current toolchain (Kotlin 2.4.21, AGP 9.4.1, Compose Multiplatform 1.12.2) the options reach the compiler but no report files are written; each destination only gets an empty file named after the module. The stability configuration is still applied: verify it with `--rerun-tasks` and check that compiled composables use `Composer.changed` (stable) rather than `Composer.changedInstance` (unstable). Editing `compose-stability.conf` does not reliably invalidate the compile, so always verify with `--rerun-tasks`.

iOS compilation from Gradle works on any host, but linking and running the simulator require macOS/Xcode:

```bash
./gradlew :sharedLogic:compileKotlinIosSimulatorArm64
```

Do not claim iOS UI behavior was verified without macOS/Xcode.

## Where changes belong

| Change | Location |
| --- | --- |
| Trading rules, cost basis, PnL, validation | `sharedLogic/.../domain/` |
| Binance parsing, caching, database access | `sharedLogic/.../data/` |
| Orchestration, intents, UI state, order execution | `sharedLogic/.../session/` |
| Android screens and navigation | `app/src/androidMain/.../ui/` |
| Android dependency wiring | `app/src/androidMain/.../di/AppModule.kt` |
| iOS presentation | `iosApp/iosApp/` |
| Firebase products, analytics and crash reporting | `gradle/libs.versions.toml` (BoM-pinned, Crashlytics plugin versioned separately) plus `app/build.gradle.kts` `androidMain` only |
| Dependency/plugin versions | `gradle/libs.versions.toml` |
| Product decisions and specs | `openspec/` |

Prefer extending existing abstractions over adding parallel ones. `TradingPorts.kt` defines the persistence/network boundaries; add a port there before adding a platform-specific dependency to `session`.

## Architecture and dependency rules

`sharedLogic` uses Clean Architecture-style package layering with MVI-flavored unidirectional data flow.

```text
domain  <-  data  <-  session  <-  app (Compose) / iosApp (SwiftUI)
```

- `domain` may import only the Kotlin standard library, kotlinx-datetime, and bignum.
- `data` depends on `domain`.
- `session` depends on `domain` and `data` interfaces/implementations.
- Native UI depends only on `session` and `domain.model`.
- Module and source-set boundaries provide compile-time enforcement; do not weaken them with convenience imports.

State flow:

```text
UI event -> AppIntent -> TradingSessionStore.dispatch -> AppUiState (StateFlow) -> UI render
```

- Screens receive an immutable `AppUiState` and a `dispatch: (AppIntent) -> Unit` callback.
- Add new user actions as `AppIntent` variants in `sharedLogic/.../session/AppIntent.kt`.
- Add derived UI flags inside `AppUiState` (for example `canSubmitOrder`) rather than in Compose.
- Never expose mutable state or repositories directly to the UI.

## Coding conventions

- Kotlin official style (`kotlin.code.style=official`), 4-space indentation, trailing commas in multi-line declarations.
- Keep packages under `org.trading.project`; follow the existing subpackage layout.
- Name screens `XxxScreen`, intents as verbs (`SubmitOrder`, `CancelLimitOrder`), state as a single `AppUiState`.
- Prefer immutable `data class` models and `StateFlow`/`Flow`. No RxJava or callback-based APIs in `commonMain`.
- Rethrow `CancellationException` in every catch-all. Use `recoverOperation` / `userMessage` from `session/DiagnosticLogger.kt` for recoverable failures.
- Use kotlinx-datetime `Instant` for wall-clock timestamps; use `TimeSource.Monotonic`/`TimeMark` for freshness and elapsed-time checks. Never use wall-clock time for freshness.
- Keep every Kotlin file at or below **500 lines**, production and test. Split by responsibility along package boundaries.
- Write KDoc only where behavior is non-obvious (accounting invariants, migration normalization, concurrency). Do not add narration comments.
- Use existing helpers before adding new ones (`divide34`, `roundedForDisplay`, `TradeMath`, `PortfolioAccounting`, `TradeStatistics`).

## Compose stability

Only `app` is compiled with the Compose compiler. `sharedLogic` must stay free of Compose dependencies, so its model types reach the UI unknown to the compiler; the types it should trust are listed in `app/compose-stability.conf`, applied by `composeCompiler {}` in `app/build.gradle.kts`.

- Every entry is a promise that the type is immutable: no `var` properties and no in-place mutation of exposed collections. Check that before adding one.
- Do not list `AppUiState`: stable types are compared with `equals()`, so it would deep-compare candles, ledger, and equity on every price tick for no skip benefit. Do not list models carrying `kotlin.time.TimeMark`.
- Lists remain unstable. Strong skipping is on by default, so identity comparison still skips unchanged subtrees; model immutability is what carries the win.
- Screens receive `AppUiState`; leaf composables take only the fields they read, so their stable parameter types can skip recomposition.

## Persistence and migrations

- Schema lives in `sharedLogic/src/commonMain/sqldelight/org/trading/project/data/persistence/*.sq`.
- Decimal columns use `TEXT AS Decimal` with `DecimalAdapter`; store canonical plain strings.
- Timestamps are UTC epoch milliseconds (`Long`) and convert to/from `Instant` at the store boundary.
- `verifyMigrations = true` and schema snapshots live in `.../sqldelight/databases/N.db`.
- To change the schema:
  1. Update the relevant `.sq` file.
  2. Add the next `N.sqm` migration (numbers are sequential; never edit an old migration).
  3. Add or update the schema snapshot used for verification.
  4. Add a migration test in `androidHostTest` when data is transformed.
- Keep wallet balances, reservations, cost basis, and ledger rows consistent within one transaction.
- Never persist a `can_trade` or `is_fresh` flag; eligibility is in-memory and derived.
- Generated SQLDelight classes are build output. Do not edit them or commit generated sources.

Important wallet semantics: `usdBalance` and `btcBalance` are **available** amounts. `totalUsd`, `totalBtc`, and `totalCostBasis` include amounts reserved by open limit orders.

Portfolio valuation semantics: `AppUiState.portfolio` is derived once by `withDerivedPortfolio()` as a `Valuation` (`Live`, `Stale`, `CashOnly`, `Unavailable`). `livePrice` is non-null only while a fresh quote is available and is the only price execution, the market/trade screens, and the equity series may read. `displayQuote` retains the last observed price for valuation display and must never reach `ExecutionEligibility`. A zero-BTC wallet is `CashOnly` at exactly `totalUsd`. The Portfolio headline, banner, unrealized PnL, and equity card render the same valuation; do not add a UI fallback to `wallet.totalUsd`.

## Testing expectations

- Add `commonTest` coverage for pure rules: parsing, decimal math, fees/slippage invariants, insufficient funds/assets, average entry price, realized/unrealized PnL, candle validation, and state transitions.
- Add `androidHostTest` integration coverage when persistence, transactions, migrations, or session wiring changes. Use `SessionTestHarness` and the real SQLDelight schema; replace only network feeds, clock, and foreground signals.
- When a test only needs an open BTC position, seed it with `walletStore.commit(...)` instead of submitting a market order; exercising the executor alongside the equity bootstrap makes integration tests timing-sensitive.
- Keep `app` tests focused on wiring and lifecycle behavior; do not duplicate domain logic there.
- A behavior change is not done until the relevant test is added or updated.
- Verify that no buy or sell path sends a trading network request.
- Manual checks for reconnects, background/foreground transitions, process restart, and offline use are expected for user-visible changes.

## Common pitfalls

- Do not rely on Vico's default y-axis step. It derives from the price magnitude
  (`10^(floor(log10(maxY))-1)`), not from the visible range, so a 1m or 15m window at BTC prices
  collapses to a single label. Fit the axis with `priceAxisScale`, publish it in the model's
  `ExtraStore`, and pass `VerticalAxis.ItemPlacer.step` plus `SnappedPriceRange`.
- Do not let an axis label be as wide as it likes. A `Size.Auto` vertical axis takes its widest
  label's full width, with no clamp to the canvas; once that reaches the chart width,
  `chart.layerBounds` is empty and `CartesianChartHost` returns before drawing anything at all —
  no grid, no labels, no line. `EquityChart` formats ticks with `formatEquityAxisLabel` (compact
  above a million, scientific beyond trillions) and caps the end axis at `END_AXIS_MAX_WIDTH`;
  keep both so an absurd account value cannot blank the chart.
- Do not put list indexes on the chart's x axis. `ChartSeries.x` holds candle `openTime` values, and
  every lookup (a volume bar's direction, a date label) reads that x, so it cannot drift when the
  visible window starts past zero. Never index a window-local list with a model x.
- Do not let the date axis reserve horizontal layer padding: `DateAxisItemPlacer` returns `null`
  from `getFirstLabelValue`/`getLastLabelValue` and insets edge labels instead. Vico subtracts that
  padding inside `Zoom.Content`, so any of it makes the volume pane scale differently from the price
  pane and pulls the bars off their candles.
- Do not choose date-axis ticks by a label count or a calendar ladder. One label is drawn every
  `stride = ceil((maxLabelWidth + 16 px) / xSpacing)` candles, so adjacent labels always keep a
  label's width between them at any zoom. The stride grid is anchored to the candles: epoch multiples
  of `stride * interval.durationMillis` for `1m`/`15m`/`1h`/`1d`, Mondays 00:00 UTC for `1w`, and
  month starts 00:00 UTC for `1M`, because `CandleValidator` accepts no other weekly or monthly open
  time. The month budget is widened by 30/28 so a 28-day February cannot overlap its neighbour.
  `1d`/`1w`/`1M` read `yyyy-MM-dd HH:mm` in the device zone, intraday `HH:mm`; the time stays so a
  tick that is not local midnight still names its instant. When no label fits whole, draw the tick
  nearest the plot centre, never the whole list.
- Do not use Vico's default `getXStep` for candles: pass `ChartSeries.xStep` (the interval duration),
  otherwise a missing candle shortens the step and compresses the rest of the series.
- Do not model the candle chart's viewport as data. Both panes render the whole series and share one
  `VicoScrollState` and one `VicoZoomState`; slicing the model per viewport is what made panning
  step whole candles and rebuild both charts on every pointer event.
- Do not expect Vico to refit the y axis on scroll: ranges are recomputed only when the model or its
  extras change. The visible window is published as an 8-candle bucket (`ChartWindowPublisher`), so
  the axis rescales once per bucket and the data lists are never rebuilt for a pan.
- Do not pass the default `drawingModelInterpolator` to `rememberCandlestickCartesianLayer` without
  remembering it: Vico's default is a new instance per composition and is part of the layer's
  `remember` key, so the chart would be rebuilt every recomposition.
- Do not duplicate the panes' bar width, spacing or axis width; they live in `ChartStyle`, and
  `ChartGeometry` derives the shared x spacing from them. A pane that measures differently pulls the
  volume bars off their candles.
- Do not build the candle chart during composition. `ChartSeries`, its decimal-to-`Double`
  conversion and both Vico layer partials are prepared off the main thread (`prepareChartOffMain`)
  and handed to `CandleChart` as one `PreparedChart`. The loading indicator is gated on the selected
  interval's payload being *drawn* (`candleChartIsLoading`), not on `chartLoading` alone, and a
  timeframe switch clears `candles` so a series can never mix one interval's candles with another
  interval's axis rules.
- Do not make trading depend on the 24-hour ticker. It is display-only and refreshes independently.
- Do not treat a reconnected WebSocket session as fresh automatically; a new live snapshot with a current session ID is required.
- Do not round stored values. Round only for display with `roundedForDisplay`/`TradeMath.displayUsd`.
- Do not use an average-entry intermediate for cost-basis relief; use direct prorata allocation.
- Do not add a platform-specific type to a `commonMain` signature. Use a port in `domain/port/`.
- Do not bypass `TradingSessionStore` from the UI, even for simple actions.
- Do not edit `local.properties`, build outputs, `.gradle`, `.kotlin`, or `.idea`; they are local/generated.
- Do not add dependencies directly to a module; record the version in `gradle/libs.versions.toml` first.
- Do not downgrade AGP below 9.4.1. Crashlytics 3.0.8 only registers
  `uploadCrashlyticsMappingFileRelease` from that patch on, so obfuscated release stack traces would
  never retrace.
- Do not let `androidHostTest` run store database calls on more than one
  `Dispatchers.Default` thread. `TestDatabase.memory()` uses the JDBC driver's single shared
  connection, and two overlapping transactions make SQLDelight throw before `BEGIN`; that leaks a
  phantom transaction on the worker. Every later write on that worker then auto-commits statement by
  statement and defers its change notifications to the phantom transaction, so the wallet and
  open-order flows freeze while the database is correct. `sharedLogic/build.gradle.kts` pins the test
  JVM to `kotlinx.coroutines.scheduler.core.pool.size=1`; keep it there.
- Do not poll session state with `yield()` in `SessionTestHarness.awaitUntil`: every suspension lets
  `runTest`'s work runner advance virtual time through the session's 1s/60s timers. `awaitUntil`
  drains due work with `TestCoroutineScheduler.runCurrent()` and blocks the test thread for the poll
  interval instead, so virtual time and the session timers stay put.

## Workflow

1. Read `openspec/project.md` and the relevant change folder before implementing a feature.
2. For non-trivial work, update or create a change proposal/spec rather than silently changing product behavior.
3. Implement the smallest change that respects the dependency rules and invariants.
4. Run the targeted tests, then `:app:assembleDebug` for Android changes.
5. Update `README.md` or `openspec/` when commands, architecture, or behavior change.
6. Report what was verified and what could not be verified (for example, iOS on a non-macOS host).

## Definition of done

- Relevant unit/integration tests pass; new behavior has coverage.
- No business logic added to Compose or SwiftUI.
- Decimal and time rules followed; no floating-point money math.
- Loading, empty, offline, stale, and recoverable-error states handled where relevant.
- No secrets, real order endpoints, or credential requirements introduced.
- No Kotlin file exceeds 500 lines.
- SQLDelight migrations and schema snapshots are consistent when the schema changes.
