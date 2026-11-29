# Proposal: 24h Statistics in the Market Header

## Why

The Market screen shows the live price and the 24h change, but the four figures a trader reads beside a price — 24h high, 24h low, 24h base-asset volume, and 24h quote volume — are already delivered by the ticker request on every refresh and then thrown away: `TickerStatistics` holds only `priceChangePercent`, and `BinanceRestSource.statistics()` parses only that field. This is a presentation gap, not a data gap.

## What Changes

- `TickerStatistics` gains `high`, `low`, `baseVolume`, `quoteVolume`, with invariants enforced at construction: `low` positive, `high >= low`, volumes non-negative.
- `BinanceRestSource.statistics()` maps `highPrice`, `lowPrice`, `volume`, `quoteVolume` and fails closed when one is missing or malformed.
- `TradeMath.displayCompactUsd` formats large USD volumes for dense rows: `1.33B`, `566.67M`, `21.84K`, two decimals, promoting on rounding (`999.999M` renders as `1.00B`).
- The Android Market screen prints the four figures in a right-hand column beside the price: `24h High`, `24h Low`, `24h Vol(BTC)`, `24h Vol(USD)`. Below 320dp of content width they stack under the price so the price never clips.
- `MetricRow` gains an optional text style so the compact rows reuse the existing label/value primitive instead of duplicating it.

## Out of Scope

- iOS presentation: `iosApp` reads no ticker field.
- Trade and Portfolio screens, and the chart.
- A ticker WebSocket stream or per-tick 24h updates; the existing 60-second REST loop stays.
- 24h figures derived from candles, and any quote-volume field on `Candle`.
- Anything that affects pricing, `canSubmitOrder`, or execution eligibility. The ticker stays display-only.

## Success Criteria

- The four figures render beside the price with grouped USD prices, BTC volume, and compact USD volume, and show `—` while the first ticker response is pending.
- A failed ticker refresh greys the figures rather than blanking them, matching the change percentage.
- No new network request; the `24h Vol(USD)` row never shows `USDT`.
- The existing 360dp Market preview keeps a single-line price and single-line stat rows.
- Shared unit and Android host tests pass; `canSubmitOrder` is unchanged.
