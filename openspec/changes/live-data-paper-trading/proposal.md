# Proposal: Live-Data Paper Trading Simulator

## Why

The project is currently a Kotlin Multiplatform template. It needs a production-minded mobile simulator that demonstrates live Binance market data, safe local order execution gated by fresh live pricing, and durable portfolio state without using real funds or authenticated trading APIs.

## What Changes

- Replace the Android template screen with a BTC/USD market and paper-trading experience.
- Load historical candlesticks over Binance REST, update the active price and current one-minute candle over WebSocket, and show display-only 24-hour statistics from the public ticker endpoint.
- Add `1m`, `15m`, `1h`, and `1d` chart intervals, with cached chart fallback when the network is unavailable.
- Add a local dual-wallet trading engine initialized once with 10,000 USD and 0 BTC.
- Execute USD-denominated market buys and sells locally at the exact fresh WebSocket price, with no fees or slippage.
- Persist wallet balances, portfolio accounting, candles, and an immutable chronological trade ledger.
- Display total portfolio value, average entry price, and unrealized/realized PnL.
- Disable order execution whenever a fresh live price is unavailable, while preserving offline access to local data.
- Consolidate Android presentation in `app` and place all framework-independent `domain`/`data`/`session` business logic in `sharedLogic/commonMain`, targeting Android and iOS. The existing `iosApp/` Xcode project consumes the shared framework for native SwiftUI; platform adapters live in `sharedLogic/androidMain` and `sharedLogic/iosMain`.
- Drive the UI with MVI-flavored unidirectional data flow: screens dispatch intents to an application-scoped session store and render a single immutable `StateFlow`; the UI never calculates fills, mutates balances, or chooses execution prices.

## Out of Scope

- Login, registration, user profiles, multi-user accounts, and cloud synchronization.
- Real orders, deposits, withdrawals, API keys, and authenticated Binance endpoints.
- Limit, stop, or other conditional orders.
- Wallet reset.
- A complete production SwiftUI simulator in this change; the iOS project receives the shared-core integration and native observation boundary for subsequent screens.
- Simulated trading fees, spread, slippage, order-book depth, and partial fills.
- Additional trading pairs and chart intervals beyond the four listed above.
- Price alerts, news, biometrics, and social features.

## Success Criteria

- A new installation opens directly into the simulator with exactly 10,000 USD and 0 BTC.
- Historical candles render after a successful REST response, and live WebSocket updates visibly refresh the active price.
- Valid buy and sell orders update both wallets and append one ledger record without any trading network request.
- Invalid, duplicate, offline, or stale-price submissions cannot create a trade or change balances.
- Balances, ledger entries, and accounting metrics survive process restart.
- Network loss produces a visible stale/offline state and disables trading without hiding cached local information.
- Expected operational failures surface as concise, actionable messages without corrupting persisted state. Unexpected fatal failures receive best-effort diagnostic logging without guaranteeing that every failure is recoverable.
- The app remains responsive and memory-bounded across reconnects, interval switches, and lifecycle transitions.
- Android provides the complete simulator experience through Compose UI and shared business logic.

Technical architecture and library decisions are defined separately in [the design](design.md).
