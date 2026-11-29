# Proposal: Background limit-order matching and fill notifications

## Why

`TradeStreamService` keeps the aggregate-trade WebSocket alive in the background, but
`TradingSessionStore.acceptTradeTick` returns early unless a kline snapshot exists, and that
snapshot is cleared when the app backgrounds. Background ticks were therefore received and
discarded: resting limit orders never filled while the user was away. Two more gaps made the
background experience incomplete: the service never reported a fill, and a user "Stop" from the
notification disabled background streaming until the process died.

## What Changes

- Match resting limit orders on every fresh aggregate-trade tick, independent of any kline snapshot.
  Price display state remains kline-backed, so no background price can authorize a manual order.
- Emit each committed limit-order fill from `TradingSessionStore.limitOrderFills` after the wallet
  and ledger transaction succeeds.
- Start `TradingSessionStore` from the service so a system-restarted (`START_STICKY`) service keeps
  matching after process death, when no UI exists to start the store.
- Post a notification per fill when the app is not visible, on a dedicated `order_fills` channel,
  with the side, quantity, limit price, and USD amount; tapping it opens the app.
- Keep the foreground notification ongoing and non-dismissible, with `FOREGROUND_SERVICE_IMMEDIATE`
  so it appears promptly.
- Clear the user-stop flag whenever the app is opened, so returning to the app always restores the
  service; the notification's Stop action now means "stop until the app is next opened".
- Stop cleanly on the Android 15+ `dataSync` foreground-service timeout so the next app open can
  restart streaming.

## Out of Scope

- Background execution on iOS; iOS never enables `BackgroundStreaming`, so its behavior is unchanged.
- Notification actions other than opening the app (no cancel-order action).
- Real trading endpoints, credentials, or any additional network calls.
- Changing execution rules: manual orders still require a foreground, fresh, current-session tick.

## Success Criteria

- A limit order that crosses its limit while the app is backgrounded is filled with no kline
  snapshot, and the fill is persisted atomically.
- A stale background tick fills nothing.
- A fill committed while the app is not visible produces exactly one notification; a foreground
  fill produces none.
- The foreground notification is ongoing and appears immediately.
- After a user Stop, opening the app starts streaming again.
- `:sharedLogic:testAndroidHostTest` and `:app:testDebugUnitTest` pass.
