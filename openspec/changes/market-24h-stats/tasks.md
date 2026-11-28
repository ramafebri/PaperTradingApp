# Implementation Tasks

The header is verified with deterministic previews and a manual Android pass; there is no Compose UI test suite for this change. The new formatting helper and the ticker mapping are covered by unit and host tests.

## 1. Domain model and parsing

- [x] 1.1 Add `high`, `low`, `baseVolume`, `quoteVolume` to `TickerStatistics` with construction invariants (`low` positive, `high >= low`, volumes non-negative) and a note that the window is rolling 24h and the figures are display-only.
- [x] 1.2 Map `highPrice`, `lowPrice`, `volume`, `quoteVolume` in `BinanceRestSource.statistics()` through a single field reader that treats a missing or non-scalar field as an error.
- [x] 1.3 Cover the mapping in `BinanceRestIntegrationTest`, plus a rejection case for a payload missing the volume figures and one with `highPrice < lowPrice`.

## 2. Formatting

- [x] 2.1 Add `TradeMath.displayCompactUsd`: `T`/`B`/`M`/`K` suffixes, two decimals, `displayUsdAmount` fallback below 1000, and promotion when rounding reaches the next unit.
- [x] 2.2 Cover boundaries in `TradeMathTest`: 999, 1000, 21841.48, 566.67M, 1.33B, 999.999M promotion, zero, negative.

## 3. Market header

- [x] 3.1 Replace the stacked price/change texts with a header that puts the price and change on the left and the four `24h` rows on the right, using `MetricRow` at 11sp.
- [x] 3.2 Add the optional style parameter to `MetricRow` so existing call sites keep their current appearance.
- [x] 3.3 Fall back to a stacked layout under 320dp of content width, and step the price from 32sp to 26sp between 320dp and 340dp so a six-digit price and the stats column both fit; keep the price single-line.
- [x] 3.4 Render `—` when the ticker is absent and grey values when `tickerStale`, without touching trading state.
- [x] 3.5 Extend `AppUiStatePreview.previewTicker` with values coherent with the 95,200 preview price (1.33B quote volume) so every preview exercises the rows.

## 4. Verification

- [x] 4.1 `./gradlew.bat :sharedLogic:testAndroidHostTest :app:testDebugUnitTest`
- [x] 4.2 `./gradlew.bat :app:assembleDebug`
- [x] 4.3 `./gradlew.bat :sharedLogic:compileKotlinIosSimulatorArm64`
- [ ] 4.4 Manual Android pass: ready, loading (ticker `null`), and stale (network blocked) states at 412dp and 360dp.
- [x] 4.5 Confirm no trading request is added and `canSubmitOrder` is unchanged.
