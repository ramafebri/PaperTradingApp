# Implementation Tasks

Android UI is verified by the maintainer with a manual pass on a device; there is no Compose UI test suite for this change. The shared rules added here are covered in `commonTest`.

## 1. Domain model

- [x] 1.1 Add `quantity: Decimal` and `isBuyerMaker: Boolean` to `TradeTick`, with no default values.
- [x] 1.2 Add derived `quoteAmount` (computed once at construction) and `takerSide`.
- [x] 1.3 Require a positive quantity in `TradeTick.init`, matching the other market models.
- [x] 1.4 Cover `quoteAmount` and the `takerSide` mapping in `TradeTickTest`.

## 2. Parser

- [x] 2.1 Map `q` and `m` in `BinanceAggTradeParser.mapEvent`; require `q > 0` and a JSON boolean `m`.
- [x] 2.2 Extend `BinanceAggTradeParserTest`: fields parsed, `q = 0` and negative rejected, missing or non-boolean `m` rejected, dedupe on `a` unchanged.

## 3. Session state

- [x] 3.1 Add `recentTrades` and `tradesConnected` to `AppUiState` plus `TRADE_TAPE_LIMIT = 20`.
- [x] 3.2 Append ticks newest first and cap the list, outside the `lastKlineSnapshot` branch, in one state update.
- [x] 3.3 Handle all three `TradeUpdate` cases: `Connected` sets the flag, `Disconnected` clears the tape and the flag.
- [x] 3.4 Cover order, cap, clearing and the kline-independent append in `TradingSessionStoreTest`.
- [x] 3.5 Feed `TradeUpdate` into `newSessionStore` from the test.

## 4. Android UI

- [x] 4.1 Extract `PanelStyles.kt` from `OrderBook.kt` so both panels share one row metric.
- [x] 4.2 Extract `Formatting.kt` (`formatClockTime`) and reuse it from `HistoryScreen`.
- [x] 4.3 Add `ui/shared/TradeTape.kt`: header, `depth` rows, placeholder padding, aggressor-side colour, `Waiting for live trades…` caption while the stream is down.
- [x] 4.4 Replace the Market screen heading with a `PrimaryTabRow` of `Order Book` / `Trades`, selected through `rememberSaveable`.
- [x] 4.5 Extract `MarketPanelSection` so previews can render either tab without the screen's internal state.
- [x] 4.6 Add preview trades to `previewState()`; add tape previews (live, connecting, 360 dp) and a Market trades-tab preview.

## 5. Verification

- [x] 5.1 `./gradlew :sharedLogic:testAndroidHostTest :app:testDebugUnitTest`
- [x] 5.2 `./gradlew :app:assembleDebug`
- [x] 5.3 `./gradlew detekt`
- [x] 5.4 Confirm no trading request is added and `canSubmitOrder` is unchanged.
- [ ] 5.5 Manual Android pass by the maintainer: tab switching, live tape, cold start, airplane mode, background/foreground, 360 dp width, and a market buy plus a limit fill with the Trades tab open.
