# Proposal: Session Store Split

## Why

Two Kotlin files were the only ones left above the repository's 500-line rule:

- `sharedLogic/.../session/TradingSessionStore.kt` — 957 lines.
- `sharedLogic/.../session/TradingSessionStoreTest.kt` — 968 lines.

`TradingSessionStore.kt` mixed state storage, intent routing, ticket input rules, order and wallet
commands, chart loading, two WebSocket streams, limit matching, and five periodic timers in one
class. The test file carried every session test plus the shared fakes. Both were hard to navigate
and would only grow.

## What Changes

The store keeps its public surface and intent routing; everything else moves into cohesive,
`internal` collaborators in the same `session/` package, each taking `SessionState` and only the
ports it needs:

| File | Responsibility |
| --- | --- |
| `TradingSessionStore.kt` | Constructor, `state`/`limitOrderFills`, controller wiring, `start()`, `dispatch()` routing, `refreshAllData()` |
| `SessionState.kt` | The single `MutableStateFlow` with `update` (derives the portfolio) and `updateRaw` (trade stream) |
| `FillFeedback.kt` | The transient fill banner and its dismiss timer |
| `TradeInputRules.kt` | Input normalization, parsing, error text, and balance checks shared by the ticket and order paths |
| `TradeTicketController.kt` | Side/type selection, amount, price, total, presets |
| `OrderController.kt` | Market/limit submit, cancel, cancel-all, modify flow |
| `WalletController.kt` | Top-up, withdraw, ledger paging |
| `ChartController.kt` | Interval loads and the live-candle merge |
| `LiveMarketFeed.kt` | Price/trade WebSockets, limit matching, live-candle persistence |
| `SessionSignals.kt` | Order book, freshness timer, 24h ticker, equity series |

The test file becomes `TradingSessionStoreFixtures` (fakes and builders, now `internal`) plus seven
per-area test classes: `TradeTicketInputsTest`, `LimitOrderTicketTest`, `TradeFeedbackTest`,
`OrderSubmissionTest`, `WalletActionsTest`, `LedgerPagingTest`, `ChartIntervalTest`.

## Out of Scope

- No behaviour change. Method bodies move verbatim; the only edits are `mutableState` → state-holder
  access, `update {` → `state.update {`, and job/stream fields moving into the controller that owns
  them.
- No new ports, intents, or intent-routing changes. `dispatch` keeps the same `when` in the store.
- The 14-parameter constructor, `start()`, `dispatch(AppIntent)`, `state`, and `limitOrderFills`
  stay exactly as they are, so `AppModule`, `IosTradingSessionFactory`, and `SessionTestHarness`
  need no edits.
- No UI, persistence, schema, or network changes.

## Success Criteria

- Every Kotlin file, production and test, is at most 500 lines; the largest session file is
  `TradingSessionStore.kt` at about 260 lines.
- `LiveMarketFeed` still performs exactly one `state.update` per price tick: it asks
  `ChartController` for the merged candle list instead of updating candles separately.
- `:sharedLogic:testAndroidHostTest` keeps all 208 tests green after every stage, including the 38
  moved session tests.
- `:app:testDebugUnitTest` and `:app:assembleDebug` pass.
