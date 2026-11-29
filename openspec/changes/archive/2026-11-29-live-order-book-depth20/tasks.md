# Implementation Tasks

The Android panels are verified by the maintainer with a manual pass on a device; there is no
Compose UI test suite for this change. The data-layer rules are covered in `commonTest`, and the
session wiring in `androidHostTest`.

## 1. Contract

- [x] 1.1 Reduce `OrderBookUpdate` to `Snapshot` and `Disconnected`; remove `Delta` and its level fields.
- [x] 1.2 Document on the sealed interface that a frame replaces the book.

## 2. Parser

- [x] 2.1 Replace `parseDepthUpdate`/`DepthUpdate` with `parseBookFrame`/`BookFrame`.
- [x] 2.2 Read only `lastUpdateId`, `bids` and `asks`; no event type, symbol or event time.
- [x] 2.3 Reject a frame with a missing/unparsable `lastUpdateId`, a missing side, an unparsable or
      non-positive price, a negative quantity, duplicate prices, unsorted levels, or both sides empty.
- [x] 2.4 Drop zero-quantity levels and trim each side to 20 (`MAX_LEVELS_PER_SIDE`).
- [x] 2.5 Cover the captured real payload and every rejection in `BinanceOrderBookParserTest`.

## 3. Frame gate

- [x] 3.1 Add `BookFrameGate`: drop frames that cannot advance `lastUpdateId`.
- [x] 3.2 Abandon the session after ten consecutive unusable payloads.
- [x] 3.3 Reset the gate per socket session so a reconnect always accepts its first frame.
- [x] 3.4 Cover ordering, the rejection run and the reset in `BookFrameGateTest`.

## 4. Source

- [x] 4.1 Remove the REST snapshot step and the `BinanceRestSource` dependency.
- [x] 4.2 Emit `Snapshot` per accepted frame with a wall-clock `receivedAt`.
- [x] 4.3 Break out of the socket loop when the gate abandons the session, then reconnect with backoff.

## 5. Session state

- [x] 5.1 Assign `Snapshot` straight to `OrderBookState.Ready`; delete `currentOrderBook`,
      `applyOrderBookDelta` and `applyDeltaToSide`.
- [x] 5.2 Track the newest accepted frame with a monotonic `TimeMark` and evaluate silence in the
      existing one-second freshness timer.
- [x] 5.3 Add `bookStateAfterSilence` with a five-second threshold and the
      `Order book is not updating` message.
- [x] 5.4 Reset the book to `Loading` on background, and clear the mark on disconnect.
- [x] 5.5 Cover the pure transition in `OrderBookStalenessTest`.
- [x] 5.6 Rewrite `OrderBookIntegrationTest` to prove replacement (an omitted level disappears, a
      quantity is replaced rather than merged) and the disconnect reset.

## 6. Removal and wiring

- [x] 6.1 Delete `OrderBookSynchronizer` and `OrderBookSynchronizerTest`.
- [x] 6.2 Delete `BinanceRestSource.orderBookSnapshot` and `parseOrderBookLevels`; drop the
      `/api/v3/depth` case from `BinanceRestIntegrationTest`.
- [x] 6.3 Update the `BinanceOrderBookSource` binding in `AppModule` for the new constructor.
- [x] 6.4 Replace the REST depth assertion in `LiveBinanceContractTest` with a stream contract test
      that fails if the payload schema changes again.

## 7. Verification

- [x] 7.1 `:sharedLogic:testAndroidHostTest` and `:app:testDebugUnitTest` pass.
- [x] 7.2 `:app:assembleDebug` succeeds; `detekt` reports no new findings.
- [x] 7.3 `LIVE_BINANCE_TEST=true` contract test parses a real frame into a non-empty book.
- [ ] 7.4 Manual device pass: books tick, stall shows the error, background and resume recover
      (maintainer).
