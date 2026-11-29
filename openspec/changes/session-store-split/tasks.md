# Implementation Tasks

One commit per stage. `:sharedLogic:testAndroidHostTest` runs and stays green after every stage.

## 1. State and fill feedback

- [x] 1.1 Add `SessionState`: the `MutableStateFlow`, `current`, `state`, `update` (derives the
      portfolio), and `updateRaw` for the trade stream.
- [x] 1.2 Add `FillFeedback`: the dismiss job, the 3s banner duration, `scheduleDismiss`, and
      `cancelDismiss`.
- [x] 1.3 Point the store at both; delete the private `update`, `fillDismissJob`, and
      `FILL_BANNER_DURATION`.

## 2. Ticket inputs

- [x] 2.1 Add `TradeInputRules` with `normalizeInput`, `parseInputAmount`, `inputErrorMessage`, and
      the insufficient-balance helpers.
- [x] 2.2 Add `TradeTicketController` for side/type selection, amount, price, total, and presets.
- [x] 2.3 Route `SelectSide`, `SelectOrderType`, `AmountChanged`, `PriceChanged`, `TotalChanged`,
      and `ApplyPreset` through it.

## 3. Orders

- [x] 3.1 Add `OrderController` with market/limit submit, cancel, cancel-all, and the modify flow.
- [x] 3.2 Route `SubmitOrder` and the limit-order intents through it.

## 4. Wallet

- [x] 4.1 Add `WalletController` with top-up, withdraw, and ledger paging.
- [x] 4.2 Route the cash intents and `LoadMoreLedger` through it; `start()` and `refreshAllData()`
      call `loadLedger()` on it.

## 5. Chart

- [x] 5.1 Add `ChartController` owning `chartJob`, `selectInterval`, `cancel`, and `mergeCandle`.
- [x] 5.2 Route `SelectInterval`/`RetryChart` and foreground refresh through it.

## 6. Live streams and signals

- [x] 6.1 Add `LiveMarketFeed` with the price/trade collectors, limit matching, live-candle
      persistence, `clearSession`, and `cancel`.
- [x] 6.2 Add `SessionSignals` with the freshness, ticker, equity-series, and order-book jobs,
      `onLiveTick`, `clearOrderBookMark`, `cancel`, `cancelTicker`, and `refreshEquitySeries`.
- [x] 6.3 Keep one `state.update` per price tick by passing the chart's merged candles into it.
- [x] 6.4 Diff the moved bodies against the pre-split `TradingSessionStore.kt`: only declarations,
      `controller.` call redirects, and the two fill-dismiss consolidations differ.

## 7. Tests

- [x] 7.1 Add `TradingSessionStoreFixtures` with `newSessionStore`, the fakes, and the
      `snapshot`/`trade`/`candle` builders, made `internal`.
- [x] 7.2 Split the 38 tests verbatim into `TradeTicketInputsTest`, `LimitOrderTicketTest`,
      `TradeFeedbackTest`, `OrderSubmissionTest`, `WalletActionsTest`, `LedgerPagingTest`, and
      `ChartIntervalTest`.
- [x] 7.3 Delete `TradingSessionStoreTest.kt`.

## 8. Docs and verification

- [x] 8.1 Add this change folder.
- [x] 8.2 Name the session controllers in the `AGENTS.md` repository map.
- [x] 8.3 Reword the `config/detekt/detekt.yml` header so it no longer claims test source sets are
      exempt from the 500-line file rule.
- [x] 8.4 Run `:sharedLogic:testAndroidHostTest`, `:app:testDebugUnitTest`, and
      `:app:assembleDebug`.
- [ ] 8.5 Manual Android pass (owner: user): market buy/sell, limit place/cancel/modify,
      top-up/withdraw, ledger paging, chart interval switching, background limit fills.
