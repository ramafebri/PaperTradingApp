# Proposal: Candle Volume Pane and BTC Quantities in the Order Book

## Why

The Market screen shows candles but no traded volume, so users cannot judge whether a price move has participation behind it. The order book on the Market screen is worse: its side-by-side layout prints only bid and ask prices, throwing away the per-level quantity that Binance already delivers and that the stacked layout on the Trade screen displays. Both figures are already fetched and parsed — this is a presentation gap, not a data gap.

## What Changes

- Add a volume pane directly below the candlestick pane and directly above the date axis on the Android Market screen: one bar per candle, green for an up candle, red for a down candle, neutral for a doji, sized by the candle's base-asset volume in BTC.
- Draw the date labels once, under the volume pane; the price pane keeps its right-hand price axis. Both panes share one scroll and zoom state so bars stay aligned under their candles while panning and pinching.
- Show quantity per order-book level, in BTC, in the side-by-side order book: `Amount (BTC) | Bid (USD) | Ask (USD) | Amount (BTC)`.
- Add `TradeMath.displayBtcAmount` for read-only BTC quantities: up to eight decimals, trailing zeros trimmed, no grouping. The order book stops formatting quantities with `String.format("%.5f")`, which truncates satoshi-level levels to `0.00001`, and stops formatting prices through a `Double`.
- Shared display code replaces the local `formatPrice`/`formatAmount` helpers in `ui/shared/OrderBook.kt`.

## Out of Scope

- USD-denominated (quote asset) volume. `Candle.volume` is base-asset volume; adding quote volume would require a domain model field, REST index 7, the stream's `q` field, validation, and tests.
- Order-book depth shading, cumulative totals, or spread figures. These need `Decimal` arithmetic, which belongs in `sharedLogic`, not in Compose; they are a separate change.
- Cumulative-volume indicators, volume moving averages, or a volume sub-chart on the Portfolio screen.
- Any new network endpoint, request weight, or credential. The change reads data already in `AppUiState`.
- iOS: `ContentView.swift` renders neither a chart nor an order book, so there is nothing to keep in parity.

## Success Criteria

- Volume bars render for every candle, sit exactly under their candle body at the initial zoom, and stay aligned after panning and pinching either pane.
- The date axis appears once, below the volume bars.
- An empty candle list, an all-zero volume series, and a zero-volume current candle render without a crash or a degenerate axis.
- Order-book levels show BTC quantities down to one satoshi (`0.00000001`) with trailing zeros trimmed, and a side shorter than the requested depth pads with blank rows instead of shifting the layout.
- No new network calls; no buy or sell path gains a request. Volume and depth remain display-only and never affect `canSubmitOrder`.
