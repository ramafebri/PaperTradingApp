# Implementation Tasks

The UI is verified with deterministic preview state and a manual Android pass; there is no Compose UI test suite for this change. The one new pure function is covered in `commonTest`.

## 1. Shared formatting

- [x] 1.1 Add `TradeMath.displayBtcAmount(value: Decimal)`: round to eight decimals for display, trim trailing zeros, keep at least one integer digit, never mutate the stored value.
- [x] 1.2 Cover it in `TradeMathTest`: satoshi value, trailing-zero trim, zero, rounding of a ninth decimal, large quantity.

## 2. Order book quantities

- [x] 2.1 Replace the local `formatPrice`/`formatAmount` `Double` formatting in `ui/shared/OrderBook.kt` with `TradeMath.displayUsdAmount` and `TradeMath.displayBtcAmount`.
- [x] 2.2 Rework the side-by-side layout to `Amount (BTC) | Bid (USD) | Ask (USD) | Amount (BTC)` with weighted, single-line, tabular-figure columns.
- [x] 2.3 Keep the stacked layout and its loading/error/empty placeholder behaviour; update its header text to match the new formatter.

## 3. Volume pane

- [x] 3.1 Move the chart out of `MarketScreen.kt` into `ui/market/CandleChart.kt` so both files stay well under 500 lines.
- [x] 3.2 Build the volume model as a single column series; colour bars per candle through a custom `ColumnProvider` keyed on candle direction.
- [x] 3.3 Add the volume host below the price host, sharing one `VicoScrollState` and one `VicoZoomState`, with `candleSpacing == columnCollectionSpacing`, equal bar/candle widths, and both end axes fixed to the same width so the two panes measure identically.
- [x] 3.4 Move the date axis under the volume pane; the price pane gets `bottomAxis = null`. Disable model animation on both panes so a live tick cannot shift one pane ahead of the other.
- [x] 3.5 Emit compact BTC axis labels and a small "Volume (BTC)" caption inside the pane.

## 4. Screen and previews

- [x] 4.1 Size the chart box for both panes and keep the loading spinner centred over the whole chart.
- [x] 4.2 Vary preview volumes (including one zero-volume candle) and add a 360dp-wide Market preview to check the four-column order book.

## 5. Verification

- [x] 5.1 `./gradlew :sharedLogic:testAndroidHostTest :app:testDebugUnitTest`
- [x] 5.2 `./gradlew :app:assembleDebug`
- [ ] 5.3 Manual Android pass: pan and pinch on both panes, switch intervals, watch a live 1m tick, open the cached chart offline, and check the order book at 20 levels on a narrow screen.
- [x] 5.4 Confirm no trading request is added and `canSubmitOrder` is unchanged.

