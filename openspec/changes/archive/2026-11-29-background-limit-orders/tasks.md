# Tasks: Background limit-order matching and fill notifications

## 1. Shared session

- [x] 1.1 Match limit orders on every trade tick instead of requiring `lastKlineSnapshot`; keep display price updates kline-backed.
- [x] 1.2 Expose `TradingSessionStore.limitOrderFills` and emit each committed fill after the ledger transaction.
- [x] 1.3 Keep the 10-second monotonic freshness rule on background ticks.

## 2. Android service

- [x] 2.1 Start the session store from `TradeStreamService` so START_STICKY restarts match without the UI.
- [x] 2.2 Post a fill notification only while the app is not visible, on a dedicated `order_fills` channel.
- [x] 2.3 Build the fill notification from the committed `Trade` using exact display formatting.
- [x] 2.4 Keep the foreground notification ongoing, non-dismissible, and immediate.
- [x] 2.5 Clear the user-stop flag when the app opens so the service restarts.
- [x] 2.6 Stop cleanly on the Android 15+ dataSync foreground-service timeout.

## 3. Tests

- [x] 3.1 Integration test: background tick fills a resting order after the kline snapshot is cleared.
- [x] 3.2 Integration test: a cold background session fills an open order with no UI.
- [x] 3.3 Unit test: start gate restarts after a user stop and does not double-start.
- [x] 3.4 Robolectric test: fill notification channel, text, side title, auto-cancel, and content intent.

## 4. Docs

- [x] 4.1 Update README background-fill behavior.
- [x] 4.2 Add this change proposal, spec, and tasks.
