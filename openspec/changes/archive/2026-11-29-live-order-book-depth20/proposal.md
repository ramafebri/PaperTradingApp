# Proposal: Live Order Book from the Partial-Book Stream

## Why

The order book on the Market and Trade screens never updates. It subscribes to Binance's
partial-book stream (`btcusdt@depth20@100ms`) but parses the payload of the *diff-depth* stream
(`e:"depthUpdate"`, `U`/`u`, `b`/`a`). Real frames carry only `lastUpdateId`, `bids` and `asks`, so
`BinanceOrderBookParser` rejected every frame and `BinanceOrderBookSource` discarded the `null`
silently. The panel therefore showed the one REST snapshot taken at connect, frozen for as long as
the screen stayed open, while prices and the trades tape kept ticking.

The pipeline around the parser also assumed deltas: `OrderBookUpdate.Delta`,
`OrderBookSynchronizer` and `TradingSessionStore.applyOrderBookDelta` merged levels into a local
book and reconciles sequence ranges. A partial-book frame is a complete top of book, so that
machinery cannot represent it: levels that leave the top 20 would never be pruned, and the
`U`/`u` bridge can never be satisfied against a partial stream.

## What Changes

- Parse the partial-book schema: `lastUpdateId`, `bids`, `asks`, with no event type, symbol or
  event time. A frame is the whole book, so `OrderBookUpdate` keeps `Snapshot` and drops `Delta`.
- Replace the REST-snapshot + sequence-synchronizer pipeline with per-frame replacement:
  each accepted frame becomes `OrderBookState.Ready`, no REST depth request, no resync.
- Validate at the data boundary: missing or unparsable fields, non-positive prices, negative
  quantities, duplicate or unsorted levels reject the whole frame and keep the last good book.
- Reject runs: ten consecutive unusable frames (~1 s) abandon the socket and reconnect, so a future
  schema change produces a visible spinner and retry instead of a frozen book.
- Staleness: a `Ready` book decays to `OrderBookState.Error("Order book is not updating")` after
  five seconds without an accepted frame, and returns to `Ready` on the next frame. Backgrounding
  resets the panel to `Loading`.
- Remove `OrderBookSynchronizer`, `DepthUpdate`, `OrderBookUpdate.Delta`, the delta merge in the
  session store, and the now-unused REST `GET /api/v3/depth` client code.
- Add contract coverage with a captured real frame and an opt-in live stream check.

## Out of Scope

- More than 20 levels per side. That needs the diff-depth stream with a tested snapshot and
  sequence bridge; the deleted code must not be revived for it.
- Depth shading, cumulative totals, spread figures, or any order-book-driven execution rule.
  The book stays display-only and never reaches `canSubmitOrder`.
- `MarketScreen.kt`, `TradeScreen.kt` and `ui/shared/OrderBook.kt`: they already render
  `AppUiState.orderBookState`, pad thin sides to the requested depth, and drop zero-size levels, so
  no UI change is required.
- iOS: `ContentView.swift` renders no order book.

## Success Criteria

- The Market book and the Trade book change several times a second, with the spread consistent
  with the live price, and stop changing only when the feed does.
- A level that leaves the stream disappears from the panel on the next frame; nothing accumulates.
- A malformed or unparsable frame leaves the previous book on screen and does not throw.
- Five seconds without a frame replaces the levels with `Failed to load` / `Order book is not
  updating`; the next frame restores the levels.
- Backgrounding and resuming restores a live book without showing levels from before the pause.
- No REST depth request exists in the app, and no new endpoint, request weight or credential is
  introduced.
