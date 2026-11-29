# PaperTradingApp Project Context

## Purpose

PaperTradingApp is an Android BTC/USD paper-trading simulator. It combines public Binance market data with a fully local, persistent trading engine. It must never place a real order or require Binance credentials.

## Existing Architecture

The Android application uses the `app` module for its Compose UI and Android entry points. The `sharedLogic` Kotlin Multiplatform module owns all business logic and targets Android and iOS; the `iosApp/` Xcode project consumes its exported framework for native SwiftUI. Separation of concerns is enforced by module and package layering:

- `sharedLogic/commonMain`: framework-independent `domain`, `data`, and `session` code shared by both platforms.
- `sharedLogic/androidMain` and `sharedLogic/iosMain`: platform drivers, clocks, networking engines, and native adapters.
- `app/androidMain`: Android-only Compose screens, theme, single-activity `Destination` navigation, Koin wiring, foreground service, and application entry point.
- `iosApp`: read-only SwiftUI shell that observes shared state for the live price and balances and toggles foreground state. It dispatches no intents and duplicates no business rules.
- `sharedLogic/commonTest` and platform test source sets hold the shared test suites.
- `gradle/libs.versions.toml`: centralized dependency and plugin versions.

Networking uses Ktor Client for HTTP and WebSocket with kotlinx.serialization for JSON, local storage uses SQLDelight, and dependency injection uses Koin. Charting uses Vico on Android, and exact-decimal arithmetic uses ionspin-kotlin/bignum.

## Product Decisions

- Use Binance `BTCUSDT` public market data, but label the quote currency `USD` throughout the UI. Do not display `USDT` as the wallet currency.
- Candle REST endpoint: `GET https://data-api.binance.vision/api/v3/klines`.
- Support chart intervals `1m`, `15m`, `1h`, `1d`, `1w`, and `1M`; default to `1m`.
- Display-only 24-hour statistics: high, low, base-asset volume, and quote volume from `GET https://data-api.binance.vision/api/v3/ticker/24hr?symbol=BTCUSDT`, refreshed on launch, foregrounding, and every 60 seconds while foregrounded. Their freshness is independent of execution pricing and never gates trading.
- WebSocket endpoints: `wss://data-stream.binance.vision/ws/btcusdt@kline_1m` for the displayed price, and the aggregate-trade stream for limit-order matching and the trade tape.
- The chart shows base-asset volume per candle (BTC) in a pane directly below the price pane and above the date axis. Volume is display-only and never feeds execution logic.
- The order book streams the partial-book depth and shows the resting quantity per level in BTC next to the USD price on both sides, on the Market screen and the Trade screen.
- The Market screen offers an Order Book tab and a Trades tab; the tape shows the newest 20 aggregate prints with time, USD price, and USD amount, tinted by the aggressor side.
- Launch directly into one local wallet with an initial balance of 10,000 USD and 0 BTC. No authentication or user accounts. Simulated USD top-ups and withdrawals are append-only, idempotent cash flows; they are not a wallet reset and never contact a payment rail or exchange.
- Trade both market and limit orders. A market order is entered as a USD amount; a limit order is entered as a USD limit price with a BTC quantity, a USD total, or both, each deriving the others. Entry presets are 25%, 50%, and Max; the modify sheet also offers 75%. Zero fees and zero slippage. Market orders fill at the captured live tick; limit orders fill at their limit price when a fresh aggregate trade crosses it. Max sell is the largest whole-cent USD amount within the BTC balance's live value and may leave residual BTC dust.
- Open limit orders reserve available USD (buy) or BTC and its prorata cost basis (sell) without changing total balances. Open orders can be modified, cancelled individually, or cancelled together.
- Include average entry price, unrealized and realized PnL, the unrealized PnL percentage, balances, reserved amounts, total portfolio value, a year-to-date equity curve, year-to-date order/volume/win-rate statistics, and a paginated, side-filterable trade history.
- No wallet-reset feature.
- Trading requires a fresh live WebSocket price. Cached REST prices, cached chart data, and the last WebSocket price after disconnect must never authorize an order.
- When live pricing is unavailable, retain access to cached charts, wallet balances, and trade history; clearly mark unavailable or stale values and disable trading.
- Portfolio valuation is one derived status: live, stale, cash-only, or unavailable. A stale quote may be shown with an as-of marker but never authorizes orders; a zero-BTC wallet values exactly at its total USD balance without a quote. The valuation is derived once in the session, and no UI layer substitutes a different value.
- On Android, a foreground service keeps the aggregate-trade stream and limit-order matching alive while the app is not visible, and posts one notification per off-screen fill. Manual orders still require a foreground app, a connected session, and a fresh live tick.
- Android navigation is a single-activity `Destination` enum saved with `rememberSaveable`; `navigation3` is declared in the version catalog but not used yet.
- iOS is a read-only shell: it displays the live price and balances and toggles foreground state. It has no trading UI and dispatches no intents.

## Engineering Conventions

- Networking: use Ktor Client for HTTP and WebSocket (`ktor-client-core`, `ktor-client-okhttp` on Android, `ktor-client-websockets`) with kotlinx.serialization JSON (`ktor-client-content-negotiation`, `ktor-serialization-kotlinx-json`). Record versions centrally in `gradle/libs.versions.toml`.
- Local storage: use SQLDelight (`app.cash.sqldelight:runtime`, `:coroutines-extensions`, `:android-driver`) with the schema in `.sq` files and versioned `.sqm` migrations. Persist exact-decimal values (balances, quantities, prices, PnL) as TEXT via column adapters; never as binary floating point.
- Dependency injection: use Koin (`io.insert-koin:koin-core`, `koin-android`, `koin-compose`) for wiring repositories, engines, and UI state.
- Testing: use MockK (`io.mockk:mockk`) for mocking in unit tests, with kotlin.test for assertions.
- Navigation: a single-activity `Destination` enum saved with `rememberSaveable`; `navigation3` is declared in the version catalog but not used yet.
- Charting: use Vico (`com.patrykandpatrick.vico:compose-m3`) and its candlestick Cartesian layer for the chart. It is Compose Multiplatform-native with a stable Android target, so the chart implementation carries to a future iOS target.
- Async and reactive state: use kotlinx-coroutines (`org.jetbrains.kotlinx:kotlinx-coroutines-core`, `:kotlinx-coroutines-android`) with Kotlin `Flow`/`StateFlow` for WebSocket streams, repository observations, and UI state. No RxJava or callback-based APIs in `commonMain` code.
- Time: use kotlinx-datetime (`org.jetbrains.kotlinx:kotlinx-datetime`) for wall-clock timestamps (candle open times, tick source/receive timestamps, trade timestamps). Freshness/age checks use a monotonic clock (`TimeSource.Monotonic` / `TimeMark`), never wall-clock time.
- Decimal arithmetic: use ionspin-kotlin/bignum (`com.ionspin.kotlin:bignum`) `BigDecimal` for all money, BTC quantity, execution price, and PnL math. Wrap it in domain types inside the `domain` package so the library does not leak into business-rule signatures. Every domain division uses 34 significant digits with `TOWARDS_ZERO`; cost-basis relief uses direct prorata allocation rather than a rounded average-entry intermediate.
- File size: every Kotlin source file, production or test, must not exceed 500 lines. When a file approaches the limit, split it by responsibility along the existing package boundaries rather than letting it grow.
- Architecture: a hybrid of Clean Architecture-style package layering and MVI-flavored unidirectional data flow. Organize `sharedLogic` into `domain`, `data`, and `session`; Android Compose belongs in `app`, and SwiftUI belongs in `iosApp`. Dependency rule: `domain` imports only the Kotlin standard library, kotlinx-datetime, and bignum; `data` depends on `domain`; `session` depends on `domain` and `data`; native UI depends only on `session` and `domain.model`. Module and source-set boundaries provide compile-time enforcement.
- Keep trading, portfolio accounting, and market-data mapping independent of UI frameworks.
- Use exact decimal arithmetic for money, BTC quantities, execution prices, and PnL. Binary floating-point arithmetic must not determine stored balances or order validity.
- Persist wallet mutations and their corresponding ledger entries atomically.
- Treat external market data as untrusted input: validate response structure, numeric values, timestamps, and candle ordering.
- Expose loading, empty, offline, stale, and recoverable error states rather than leaving outdated information presented as live.
- Use MVI-flavored unidirectional data flow: UI events are dispatched as intents to the application session store, and screens render a single immutable `StateFlow`. UI code never calculates fills, mutates balances, or chooses execution prices.
- Do not add API keys, authentication secrets, or real-trading endpoints.

## Verification

- Run the existing common and Android unit tests.
- Add common tests for trading arithmetic, insufficient funds/assets, average entry price, PnL, persistence recovery, and market-data mapping.
- Manually exercise Android UI behavior, including reconnects, background/foreground transitions, process restart, and offline use; this change does not require an automated UI-test suite.
- Verify that no buy, sell, top-up, or withdraw action sends a trading network request.
- Manually verify background fills, fill notifications, and the connectivity banner on a device.
