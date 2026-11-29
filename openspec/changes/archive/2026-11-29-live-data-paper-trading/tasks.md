# Implementation Tasks

Each task is scoped to at most two hours and has one primary deliverable. Logic and infrastructure tasks include focused tests using the existing kotlin.test/MockK conventions. UI tasks are verified manually with preview or deterministic fake state; this change does not add an automated UI-test suite.

## 1. Project setup and infrastructure

- [x] 1.0 Consolidate the template's `androidApp` and `sharedUI` modules into a single `app` module (Kotlin Multiplatform plugin, Android target, `commonMain`/`androidMain`/`commonTest`/`androidUnitTest` source sets); update `settings.gradle.kts` to remove `:androidApp` and `:sharedUI`, add `:app`, and keep `:sharedLogic`; keep the `iosApp/` Xcode project untouched so it keeps building against `:sharedLogic`; set the package structure to `domain`/`data`/`session` in `commonMain` and `ui`/`di` in `androidMain`; verify the template still builds and runs.
- [x] 1.1 Apply the Kotlin serialization plugin and add the existing catalog dependencies for Ktor, serialization, coroutines, datetime, bignum, and Koin to the `app` module's `commonMain` source set; verify Android compilation.
- [x] 1.2 Apply and configure the SQLDelight plugin, runtime, coroutine extensions, Android driver, schema versioning, and migration verification in the `app` module; verify the SQLDelight Gradle tasks are registered.
- [x] 1.3 Add Vico, Navigation 3, and Koin Compose to the `app` module's `androidMain` source set, add the Android `INTERNET` permission, and verify Android compilation.
- [x] 1.4 Add the Android application class, initialize Koin, register it in the manifest, and expose application foreground state through an application-scoped observable without changing template behavior.
- [x] 1.5 Define exact-decimal wallet, candle, tick, ticker-statistics, order, trade, and portfolio models, including canonical decimal validation tests.
- [x] 1.6 Implement the canonical `wallet` and `trade` SQLDelight schema, decimal column adapters, fixed wallet ID, unique `local_order_id`, auto-increment `ledger_id`, and append-only triggers; verify generated-database compilation.
- [x] 1.7 Implement the separate `candle_cache` metadata and `candle` OHLCV schema, foreign keys, and cache query definitions.
- [x] 1.8 Implement insert-only-if-absent wallet initialization and wallet observation; test first launch and non-destructive repeated initialization.
- [x] 1.9 Implement revision-checked atomic commits of precomputed trade transitions with durable `local_order_id` idempotency; test rollback and retry behavior after each transaction step.
- [x] 1.10 Implement candle-cache reads, transactional refresh/upsert, per-series 500-row pruning, metadata updates, and fallback behavior with repository tests.
- [x] 1.11 Implement Binance REST DTO mapping and complete-response candle validation, including OHLC/timestamp rules and duplicate/conflict tests.
- [x] 1.12 Implement 500-candle REST retrieval for the selected interval with cancellation of obsolete requests and responses; test rapid interval changes.
- [x] 1.13 Implement WebSocket event mapping, symbol/interval/OHLC/timestamp validation, session ordering, and duplicate handling with parser tests.
- [x] 1.14 Implement the foreground-driven application WebSocket connection, session identity/invalidation, and 1–30-second exponential-backoff reconnect with lifecycle tests.
- [x] 1.15 Implement the 10-second monotonic execution-freshness rule and 1-second foreground reevaluation timer with deterministic clock tests.
- [x] 1.16 Implement 24-hour ticker mapping, launch/foreground/60-second refresh, and independent stale/unavailable states with tests proving ticker failure does not gate trading.

- [x] 1.17 Move `domain`, `data`, `session`, SQLDelight schema, and shared tests into `sharedLogic/commonMain`; retain Compose and Android DI in `app` and preserve Android behavior.
- [x] 1.18 Add iOS SQLDelight, Ktor Darwin, wall-clock, and native session adapters to `sharedLogic/iosMain`; export the shared framework to the existing SwiftUI project and verify compilation where the host supports it.

## 2. Trading and portfolio

- [x] 2.1 Implement centralized 34-digit `TOWARDS_ZERO` division, order quantity, and separate display-rounding functions with exact-decimal tests.
- [x] 2.2 Implement USD amount parsing and side-specific 25%/50%/Max presets, including whole-cent flooring and Max-sell dust tests.
- [x] 2.3 Implement review state that creates one `local_order_id` per review and exposes it for saved UI state; test review/retry identity behavior.
- [x] 2.4 Implement the serialized executor's atomic capture of the latest accepted tick with foreground/session/latest-tick/freshness checks and immutable-snapshot tests.
- [x] 2.5 Connect the executor to revision-checked repository commits, balance revalidation, actual-fill results, and idempotent retries; test duplicate taps and persistence failures.
- [x] 2.6 Implement direct prorata cost-basis relief, realized PnL, derived average entry, residual dust, and full-close behavior with repeating-decimal and consecutive-partial-sell tests.
- [x] 2.7 Implement total valuation and unrealized PnL as `BTC balance × price − remaining cost basis`, including stale/unavailable-price tests.
- [x] 2.8 Implement newest-first `ledger_id` keyset pagination and restart restoration with deterministic repository tests.

## 3. Android presentation

- [x] 3.1 Implement the Binance-inspired dark theme, tabular numeric typography, and shared card/button/input styling in the `ui` package.
- [x] 3.2 Implement the Navigation 3 bottom-navigation scaffold with Market, Trade, Portfolio, and History destinations and Market-to-Trade side preselection.
- [x] 3.3 Implement the Market header with BTC/USD identity, live/stale price, signed 24-hour percentage, timestamp, and independent neutral/stale/unavailable ticker behavior.
- [x] 3.4 Implement the Vico candlestick chart, interval selector, loading/error/cache states, and obsolete-response protection on the Market screen.
- [x] 3.5 Implement the Trade screen's side toggle, reference price, USD input, presets, available balance, validation, and Review Order eligibility.
- [x] 3.6 Implement the indicative order-review modal, Confirm/Cancel behavior, disabled submission controls, and actual committed-fill feedback.
- [x] 3.7 Implement the Portfolio screen layout with balances, total valuation, average entry, and realized/unrealized PnL.
- [x] 3.8 Implement the History screen with lazy `ledger_id`-paginated entries, deterministic newest-first ordering, local timestamps, and empty state.
- [x] 3.9 Retain and restore the review `local_order_id` in Android saved UI state across rotation/recreation; manually verify idempotent retry without relying on back-stack restoration alone.
- [x] 3.10 Wire Market loading, offline-cache, reconnecting, and chart-error states while retaining valid cached content.
- [x] 3.11 Wire Trade validation, live-pricing, and recoverable-error states, ensuring ticker failure never disables otherwise eligible trading.
- [x] 3.12 Wire Portfolio stale/unavailable valuation and database-error states while preserving persisted balances and accounting content.
- [x] 3.13 Wire History recoverable database-error states while preserving valid cached ledger content.
- [x] 3.14 Connect background/foreground UI behavior to the application session so backgrounding invalidates execution and resume requires a new session tick.

## 4. Reliability

- [x] 4.1 Add feature error boundaries for expected network, parsing, database, validation, and repository failures; test recoverable-state mapping and persisted-state preservation.
- [x] 4.2 Add structured supervisor/coroutine exception handling with diagnostic logging and explicit `CancellationException` rethrow tests.
- [x] 4.3 Add a global uncaught-exception handler limited to best-effort diagnostic logging, without unsafe continued UI execution or a no-crash guarantee.
- [x] 4.4 Map domain/infrastructure failures to concise user messages and meaningful retry actions; keep raw exceptions and stack traces in diagnostics only.
- [x] 4.5 Move network, database, and heavy decimal work to appropriate background dispatchers and verify lazy candle/ledger rendering.
- [x] 4.6 Audit screen collectors, chart jobs, shared-stream ownership, reconnects, and interval switches for cancellation, duplicate subscriptions, and retained UI references.

## 5. Verification

- [x] 5.1 Run `./gradlew :app:testDebugUnitTest` and confirm coverage of arithmetic, presets, affordability, freshness, snapshots, idempotency, and accounting.
- [x] 5.2 Run the actual-driver repository tests for initialization, atomicity, migrations, ledger pagination, cache metadata, fallback, and foreign keys.
- [x] 5.3 Run market-data parser/lifecycle tests for complete REST rejection, single-event WebSocket rejection, duplicates/conflicts, reconnects, freshness, and ticker independence.
- [x] 5.4 Build Android with `./gradlew :app:assembleDebug`.
- [ ] 5.5 Manually verify first launch, all chart intervals, loading/offline cache states, 24-hour statistics refresh/failure, and neutral live-price behavior when statistics are unavailable.
- [ ] 5.6 Manually verify buy/sell/presets, Max-sell dust, insufficient funds/assets, fresh-tick eligibility, indicative review, actual fill after price changes, repeated confirmation, and rotation/recreation without duplicate fills.
- [ ] 5.7 Manually verify disconnect/reconnect, background/resume requiring a new tick, offline balances/history, process restart, and saved-review idempotent retry.
- [ ] 5.8 Confirm network traffic contains only public candle, ticker, and WebSocket market-data requests and no real order submission.
- [ ] 5.9 Exercise repeated reconnects, interval switches, and navigation cycles while monitoring for ANR, duplicate streams, and memory growth.
