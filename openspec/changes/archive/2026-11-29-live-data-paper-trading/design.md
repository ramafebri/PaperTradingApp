# Design: Live-Data Paper Trading Simulator

## Architecture

The `sharedLogic` Kotlin Multiplatform module contains all business logic and targets Android and iOS. The Android `app` module supplies Compose presentation and Android entry points; the `iosApp` Xcode project supplies native SwiftUI presentation and consumes the exported `SharedLogic` framework. Clean Architecture-style layering organizes the shared core, and MVI-flavored unidirectional data flow drives both native UIs. `domain` owns models and deterministic rules; `data` provides REST, WebSocket, database, clock, and connectivity capabilities behind ports; `session` holds the application-scoped store. These packages live in `sharedLogic/commonMain`, with platform drivers and native adapters in `sharedLogic/androidMain` and `sharedLogic/iosMain`. Compose and Android DI remain in `app/androidMain`; SwiftUI observes shared immutable state and dispatches shared intents without duplicating business rules.

Networking is implemented with Ktor Client: `ktor-client-okhttp` as the Android engine, `ktor-client-websockets` for the Binance kline stream, and `ktor-client-content-negotiation` with `kotlinx-serialization-json` for REST payload mapping. WebSocket events are exposed as a cold `Flow` (kotlinx-coroutines) so collectors apply structured concurrency for reconnect, freshness, and interval switching; repositories and stores expose `StateFlow` for observable wallet, portfolio, and UI state. Wall-clock timestamps (candle open times, tick source/receive times, trade records) use kotlinx-datetime `Instant`; freshness age checks use a monotonic `TimeSource.Monotonic` clock.

Local persistence uses SQLDelight: the schema lives in `.sq` files with versioned `.sqm` migrations, and DAO-style queries are exposed to the repositories as suspend functions and `Flow`s via `coroutines-extensions`. Dependencies (repositories, trading engine, market-data sources, stores) are wired with Koin, keeping `domain` and `session` constructors injectable and Android UI supplied through `koin-compose`.

Android UI navigation uses Navigation 3: destinations are keys on an explicit back stack rendered by `NavDisplay`, with `rememberNavBackStack` and a `SavedStateConfiguration` preserving destination state across rotation and recreation. The review's `local_order_id` is separately retained in saved UI state; back-stack restoration alone is not the idempotency mechanism. Repository uniqueness by `local_order_id` remains the durable backstop, so recreating or retrying a review cannot produce a second fill.

The candlestick chart is rendered with Vico (`com.patrykandpatrick.vico:compose-m3`) using its candlestick Cartesian layer; Vico is Compose Multiplatform with a stable Android target, keeping the chart implementation portable to a future iOS target. The UI maps validated domain candles to Vico's chart models; chart coordinates are display-only values and never feed order math, balances, or accounting. All exact-decimal math (balances, quantities, prices, PnL) uses `BigDecimal` from ionspin-kotlin/bignum (`com.ionspin.kotlin:bignum`); the `domain` package wraps it in domain types so the library does not leak into business-rule signatures.

Recommended boundaries, each mapping to packages in the shared module:

- **Market data repository** (`data.market`, `data.repository`): REST candle and display-only ticker retrieval, WebSocket protocol handling, selected interval, cache reads/writes, payload validation, and freshness state.
- **Trading engine** (`domain.math`, `session` order executor): immutable order command validation, execution-start price snapshot capture, wallet transitions, and accounting calculations.
- **Portfolio repository** (`data.persistence`, `data.repository`): single-wallet initialization, atomic idempotent trade commits, ledger queries, and cached chart storage.
- **Application session/store** (`session`): one foreground-scoped WebSocket, ticker poller, reconnect job, and freshness timer; observable UI state; order submission serialization; and user-facing errors. Screens observe this session but do not own its connection.

UI code must not calculate order fills, mutate balances, or independently choose an execution price.

### Package Structure

```
sharedLogic/src/
├── commonMain/kotlin/org/trading/project/
│   ├── domain/               Models, decimal math, trading rules, ports
│   ├── data/                 Binance clients, SQLDelight persistence, repositories
│   └── session/              TradingSessionStore, AppUiState, AppIntent, OrderExecutor
├── commonMain/sqldelight/    Shared schema and migrations
├── androidMain/              Android SQLDelight driver and platform factories
├── iosMain/                  iOS SQLDelight driver, Darwin networking, Swift adapters
└── commonTest/               Deterministic shared business and market-data tests
app/src/androidMain/          Compose UI, Android DI, application entry point
iosApp/iosApp/                SwiftUI views and shared-framework observation
```

### Package Dependency Rules

| Package | May depend on | Must not depend on |
|---|---|---|
| `domain` | Kotlin stdlib, kotlinx-datetime, bignum | Android SDK, Ktor, SQLDelight, Compose, and the other app packages |
| `data` | `domain` | `session`, `ui` |
| `session` | `domain`; `data` implementations supplied via Koin | Compose/Android UI |
| `ui` | `session`, `domain.model` | `data`, Ktor, SQLDelight |

The `commonMain`/`androidMain` source-set split is the compile-time backstop for the framework-free core; within a source set, these rules are enforced by code review, with an ArchUnit-style test as an optional later addition if violations appear.

## UI Architecture

The Android UI is organized into four main screens with bottom navigation, using a Binance-inspired dark theme adapted for simplicity.

### Navigation Structure

Navigation 3 manages an explicit back stack with the following destinations:

- **Market** (default): Chart, live price, interval selector, quick Buy/Sell access
- **Trade**: Order entry with amount input, presets, and confirmation modal
- **Portfolio**: Balances, total valuation, average entry price, PnL metrics
- **History**: Chronological trade ledger

The bottom navigation bar remains visible across all main screens. The Market screen is the launch destination. Tapping Buy or Sell from Market navigates to Trade with the corresponding side pre-selected.

Order confirmation is presented as a modal dialog over the Trade screen, not as a separate destination. This keeps the navigation graph flat and preserves the back stack for the four primary screens.

### Theme and Styling

The app uses a dark color scheme inspired by Binance:

| Element | Color | Usage |
|---------|-------|-------|
| Background primary | `#0B0E11` | Main screen background |
| Background secondary | `#1E2329` | Cards, elevated surfaces |
| Buy/Long | `#0ECB81` | Buy buttons, positive PnL, up candles |
| Sell/Short | `#F6465D` | Sell buttons, negative PnL, down candles |
| Accent | `#F0B90B` | Selected tab, highlights, badges |
| Text primary | `#FFFFFF` | Main text, prices |
| Text secondary | `#848E9C` | Labels, timestamps, inactive tabs |

Typography uses tabular figures for numeric alignment. USD values display with 2 decimal places; BTC values display with 8 decimal places.

### Screen Layouts

**Market Screen**
- Top bar: BTC/USD pair label, live/stale indicator
- Price section: Large bold price, 24h change (colored), timestamp
- Chart section: Interval selector (1m/15m/1h/1d), candlestick chart
- Bottom: Buy and Sell buttons (green/red, full width)

**Trade Screen**
- Top: Buy/Sell toggle (segmented control)
- Price reference: Current execution price
- Input section: USD amount field, preset buttons (25%/50%/Max), available balance
- Bottom: Review Order button (color matches selected side)
- Modal: Order confirmation with side, amount, quantity, price

**Portfolio Screen**
- Top: Total portfolio value (large, prominent)
- Balances: USD and BTC cards with amounts
- Metrics: Average entry price, unrealized PnL (colored), realized PnL
- Stale indicator when valuation is not current

**History Screen**
- List of trade entries, newest first
- Each entry: side icon (colored), amount, quantity, price, timestamp
- Empty state when no trades exist

### State Management

The UI follows MVI-flavored unidirectional data flow. Each screen observes a single immutable `StateFlow` emitted by the application session/store layer, and UI events (button taps, input changes) are dispatched as intents (`AppIntent`) to the session store, which is the only writer of UI state. The UI never calculates fills, mutates balances, or chooses execution prices.

Loading, error, and stale states are explicitly modeled in the UI state and rendered as banners, disabled controls, or placeholder content.

## Market Data

Use `symbol=BTCUSDT` and the selected `interval` with `GET /api/v3/klines`. Request the 500 most recent candles (`limit=500`) and map Binance's array fields explicitly. Hold only the selected interval's candles in memory rather than all intervals at once.

Validate a complete REST response before applying it to domain state or cache. Every candle must have finite positive OHLC prices, non-negative volume, coherent positive timestamps with close time after open time and compatibility with the selected interval, and valid OHLC relationships: `high >= open`, `high >= close`, `low <= open`, `low <= close`, and `high >= low`. If any item is invalid, reject the entire refresh and retain the previous cache rather than applying a partial response. Sort accepted candles by ascending open time. Identical duplicate candles may be deduplicated by open time; conflicting candles for the same open time invalidate the refresh.

Subscribe to `wss://data-stream.binance.vision/ws/btcusdt@kline_1m`. A valid event must identify `BTCUSDT` and `1m`, satisfy the same OHLC and timestamp rules, and have nondecreasing source-event and candle-open times within its session. Ignore older events, exact duplicate events, or conflicting duplicate data without updating active price, freshness, chart, or cache. Use each accepted event's candle close as the active price, regardless of whether that candle is closed. Merge it into the visible chart only when the selected interval is `1m`; other intervals use their REST snapshots and the same active-price ticker.

When the connection drops, reconnect with exponential backoff: start at a 1-second delay, double it per failed attempt up to a 30-second cap, and reset it once a session connects; keep retrying while the app is foregrounded.

Load display-only 24-hour statistics from `GET https://data-api.binance.vision/api/v3/ticker/24hr?symbol=BTCUSDT` and display its `priceChangePercent` with sign and direction color. Refresh on launch, foregrounding, and every 60 seconds while foregrounded. The latest successful statistics may remain in memory with their update timestamp. Mark them stale after a refresh failure or while foreground recovery is awaiting a new response, and show unavailable when none exists. Ticker freshness is independent of execution-price freshness: ticker failure never disables otherwise eligible trading and never participates in execution or portfolio accounting. If the live price is available but the 24-hour statistics are stale or unavailable, use neutral price coloring rather than implying a current direction.

Chart time labels use device-local `yyyy-MM-dd HH:mm` for every interval. `1d` candles open at 00:00 UTC on Binance's UTC-aligned day boundaries, so a daily label shows the same local time (for example `07:00` in Asia/Jakarta) on every candle.

A price snapshot includes price, source event timestamp, local receive timestamp, a monotonic freshness mark, and a connection/session identity. The UI may show the latest received price as stale, but execution requires all of the following at the executor's atomic capture:

1. The app is foregrounded and the current WebSocket session is connected.
2. At least one valid tick has been received in that session.
3. The latest accepted tick has not exceeded the freshness threshold.
4. The captured tick still belongs to the current session and is the latest accepted tick.

The review quote does not bind execution. The captured snapshot is immutable for that submission, including its database transaction, as defined in Order Semantics.

Use a 10-second freshness threshold and a monotonic local clock (`TimeSource.Monotonic`/`TimeMark`) for age checks; wall-clock time (kotlinx-datetime `Instant`) and source-event timestamps are recorded for ordering, display, and audit but never used to judge freshness, so device clock changes or delayed wall-clock values cannot extend or fabricate freshness. A drop, timeout, app backgrounding, or session replacement immediately makes execution unavailable. Reconnection alone is insufficient: a new valid tick is required. Freshness is re-evaluated on a 1-second timer in the application session scope, so trading is disabled within about a second of the threshold crossing even when no new tick or disconnect event arrives; the timer is cancelled on backgrounding.

## Order Semantics

The user enters a positive USD amount. For a buy, it is the USD debited. For a sell, it is the USD market value of BTC credited. Quantity is `USD amount / execution price` for both sides. The amount field accepts digits and a single decimal point with at most 2 decimal places; signs, exponent notation, and thousand separators are rejected.

Presets calculate from the currently available balance:

- Buy 25% / 50% / Max: 25% / 50% / 100% of available USD.
- Sell 25% / 50% / Max: 25% / 50% / 100% of current BTC's live USD value.

Preset amounts are floored to 2 decimal places so a Max preset never exceeds the available balance. Max sell therefore means the largest whole-cent USD amount not exceeding the BTC balance's live value; it does not guarantee full liquidation. Because the USD amount is floored and quantity is truncated, Max sell may leave residual BTC dust. No hidden full-position special case changes the reviewed amount or quantity formula.

A preset populates a reviewable amount; it does not bypass confirmation. The confirmation displays side, USD amount, estimated BTC quantity, and estimated execution price. These values are indicative because the actual fill uses the execution snapshot captured at confirmation.

Creating a review generates one unique `local_order_id`, retained in saved UI state across recreation and used by every confirmation tap or retry of that review. A new review receives a new identifier. The unique trade constraint and repository idempotency check ensure that a retry of an already committed identifier returns the original fill without another wallet mutation.

Order submissions are serialized. At confirmation, the executor atomically captures the latest accepted tick at execution start and verifies that the app is foregrounded, the tick belongs to the current session and is still latest, its monotonic age is within the freshness threshold, and current wallet balances are sufficient. This immutable price snapshot determines the fill and does not change if a newer tick arrives while the database transaction runs. The amount and affordability are revalidated against that snapshot. Only a committed trade appears as successful, and the UI displays the actual fill afterward. Controls remain disabled while a submission is being committed; a second tap, retry, or lifecycle callback with the same identifier cannot create a duplicate fill.

The engine rejects invalid numeric values and affordability, freshness, or session violations without partial mutation. A zero balance or dust balance that cannot produce a positive valid order leaves execution disabled with an explanatory message.

## Decimal Arithmetic

All money, quantity, price, and PnL math uses bignum `BigDecimal` wrapped in domain types. Addition, subtraction, and multiplication run at default unlimited precision (no `DecimalMode`). Every domain division uses `DecimalMode(decimalPrecision = 34, roundingMode = RoundingMode.TOWARDS_ZERO)` at the divide call site. Centralize the operations in domain functions such as `TradeMath.quantityFor` and `PortfolioAccounting.costBasisRelieved`/`averageEntry`; do not attach different modes to `BigDecimal` instances at creation.

Order quantity is `Q = truncate34(A / P)`:

- A buy debits exactly `A` and credits a quantity never exceeding the exact quotient.
- A sell credits exactly `A` and debits a truncated quantity that, given `A ≤ BTC balance × P`, cannot exceed the available BTC balance.
- Flooring a Max-sell amount to cents generally makes `A` smaller than `BTC balance × P`, so residual BTC dust is valid and expected.
- A truncated quantity of zero is rejected and leaves execution disabled.

Accounting divisions use the same precision and rounding. Cost-basis relief is calculated directly as `truncate34((remaining cost basis × quantity sold) / pre-sale BTC balance)`, never through a rounded average-entry intermediate. Average entry is derived for display with the same division rule. Since order quantities and cost-basis allocations are non-negative, truncation never rounds those debits or allocations upward. Realized PnL may be negative and is calculated by addition and subtraction after the specified allocation.

Display rounding is separate from stored values: USD renders at 2 decimal places and BTC at 8 via `roundToDigitPositionAfterDecimalPoint(..., ROUND_HALF_AWAY_FROM_ZERO)`, and rounded display values are never written back to state.

## Atomic Persistence

[The database schema proposal](database-schema.md) is the single canonical persistence design. It defines one fixed-ID wallet row with a state `revision`, an append-only `trade` table keyed by auto-incrementing `ledger_id` and unique `local_order_id`, separate `candle_cache` metadata and `candle` OHLCV rows, append-only triggers, and revision-checked trade commits. SQLDelight owns the database schema version; `wallet.revision` is not a schema version. Other documents must use these names rather than maintaining alternate table definitions.

All balance, quantity, price, and PnL columns are TEXT holding canonical decimal strings via column adapters; timestamps are INTEGER epoch milliseconds. Persist decimal values using `toPlainString`/`fromString`, never binary floating point. SQLDelight `.sqm` migrations must preserve existing balances, accounting inputs, ledger identifiers, and history.

A successful trade commits the new wallet balances, updated remaining cost basis and cumulative realized PnL, and its trade row in one SQLDelight transaction. Ledger queries order by `ledger_id` descending — insertion order equals commit order — never by timestamps, since fills can share a source timestamp and wall-clock time can move backward. If any part fails, none changes. Accounting state is stored, not derived by ledger replay; average entry price, unrealized PnL, and total valuation are derived and never persisted. Initialization inserts the starting wallet only when absent and never overwrites an existing wallet.

Each candle write keeps only the 500 newest candles per symbol-interval pair, evicting older rows in the same transaction, so the cache stays bounded at roughly 2,000 rows regardless of app age. Cache metadata distinguishes REST refreshes from one-minute WebSocket writes.

## Portfolio Accounting

For BTC balance `B`, remaining cost basis `C`, and a fresh or stale displayed price `P`:

- Total portfolio value = USD balance + `B × P`.
- Average entry price = `divide34TowardsZero(C, B)` when `B > 0`, otherwise zero or not applicable consistently.
- Unrealized PnL = `B × P − C`, mathematically equivalent to `B × (P − average entry)` without propagating average-entry display rounding.
- Realized PnL is the stored cumulative sum of sell proceeds minus cost basis relieved by sells.

Use average-cost accounting. A buy adds its full USD amount to remaining cost basis. A sell of quantity `Q` for USD amount `A` removes `R = truncate34((C × Q) / B)` from cost basis and adds `A − R` to realized PnL using the pre-sale `B` and `C`. It does not calculate `R` through a rounded average-entry intermediate.

A partial sell introduces no new acquisition price. Average entry remains conceptually unchanged, although its derived decimal representation may differ by a representable rounding unit; exact expected results follow the formulas above rather than a bit-for-bit equality assertion. When BTC reaches zero, remaining cost basis and average entry become zero; realized PnL remains cumulative.

With no usable price, show persisted balances and accounting based on stored cost basis, but mark total portfolio value and unrealized PnL unavailable rather than presenting an old valuation as current. A stale valuation may be shown only with an explicit stale timestamp/status.

## Failure and Lifecycle Behavior

- REST failure or complete-response validation failure with cache: retain cached candles with an offline/stale indicator and apply no partial refresh.
- REST failure without cache: show a retryable chart error and empty state.
- Ticker failure: retain statistics as stale or show unavailable independently; never disable otherwise eligible trading or alter execution/accounting.
- WebSocket failure: retain chart and local portfolio access, show a banner, and disable both order sides.
- Invalid, duplicate-conflicting, or obsolete tick: ignore only that event; do not update price, freshness, chart, cache, or valuation.
- Rapid interval changes: cancel obsolete chart requests without cancelling the shared one-minute execution-price stream.
- Navigation or rotation: release screen collectors while retaining the application-level stream and saved review `local_order_id`; do not duplicate collectors or fills.
- Backgrounding: invalidate execution immediately, then cancel the shared WebSocket, reconnect work, ticker polling, and freshness timer. Foregrounding creates a new session and requires a fresh valid tick before execution.
- Expected operation failure: contain it at a feature error boundary and expose a recoverable state without changing previously persisted data.
- Coroutine cancellation: rethrow `CancellationException`; never swallow it or present normal cancellation as an operational error.
- Database failure: do not claim a trade succeeded; preserve a recoverable error state and atomic wallet/ledger behavior.
- Fatal uncaught exception: perform best-effort diagnostic logging without unsafe continued UI execution. The process may terminate, but atomic persistence must prevent partial trade commits.
- Process restart: restore persisted wallet and ledger first, then cached chart, then attempt live data. Never reinitialize an existing wallet. A restored review identifier retries idempotently against any already committed fill, and trading remains disabled until a new session tick arrives.

## Testing Strategy

Common deterministic tests cover exact arithmetic, Max-sell dust, repeating-decimal and consecutive-partial-sell accounting, full closure, residual positions, validation, repeated submissions with restored identifiers, immutable execution snapshots, freshness, malformed data, and atomic repository behavior using MockK fakes. Platform tests cover actual database round trips, revision-checked idempotency, `ledger_id` pagination, cache metadata, and migrations. Failure-injection tests cover feature error boundaries, diagnostic logging, and `CancellationException` propagation without asserting recovery from arbitrary fatal exceptions.

Market-data tests cover complete REST response rejection without partial cache mutation, OHLC/timestamp/ordering rules, duplicate and conflicting payloads, obsolete interval responses, reconnects, application foreground ownership, and independent 24-hour ticker refresh/stale behavior. Network contract tests use recorded representative REST, ticker, and WebSocket payloads; live endpoint smoke tests are optional and must not be the only coverage.

Android UI/integration verification is manual in this change; no automated UI-test suite is required. Manually verify initial load, interval switching, fresh-tick eligibility, disconnect/background disabling, reconnect requiring a new tick, indicative review and actual fill, ticker failure with eligible trading, offline cache/balances/history, navigation/recreation without duplicate fills, saved order identifiers, and restart restoration. Use deterministic fake market data where useful for manual development builds, but do not add a UI-test framework or automated UI-test task.
