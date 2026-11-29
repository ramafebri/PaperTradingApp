# Implementation Tasks

Stages 1 and 2 are Android display work with pure unit tests. Stages 3-5 replace the sliced-model
viewport with Vico's native scroll and need a manual device pass.

## 1. Series and volume colours

- [x] 1.1 Add `ui/market/chart/ChartSeries`: absolute `openTime` x values, decimal strings converted
      to `Double` once, per-candle directions, `xStep` from the interval, and a timestamp-based
      `directionAt(x)`.
- [x] 1.2 Add `ChartWindow`, the visible slice as a view over the series lists, carrying the
      visible-window `priceAxisScale`.
- [x] 1.3 Make `CandleVolumeColumns` read `ChartSeries.directionAt(entry.x)`.
- [x] 1.4 Move the axis formatters out of `CandleChart.kt` (`chart/ChartFormatters.kt`).
- [x] 1.5 Pass `getXStep = series.xStep` to both charts and remember the lambda.
- [x] 1.6 Cover `ChartSeries` in `ChartSeriesTest`: x is candle time, directions resolve at a
      window starting at 470 of 500, doji is neutral, unknown x is neutral, empty history, single
      candle window, window alignment.

## 2. Date axis

- [x] 2.1 Add `DateAxisTicks`: step ladder, calendar-aligned ticks (hour, UTC day, Monday, month
      start), per-interval formats, and the year rule.
- [x] 2.2 Add `DateAxisItemPlacer`: no first/last label values, zero layer margins, label count from
      the plot width, edge inset, and the text cache the formatter reads.
- [x] 2.3 Wire the placer and formatter into the volume pane's bottom axis.
- [x] 2.4 Cover `DateAxisTicks` in `DateAxisTicksTest`: every interval gets 2-4 labels inside the
      window, intraday ticks sit on interval boundaries, daily ticks sit on UTC Mondays, monthly
      ticks are month starts, the year appears only across a year boundary, per-interval formats,
      and a display-zone change moves the text but not the ticks.
- [x] 2.5 Add a chart-only preview at 360dp with the preview candles.

## 3. Geometry parity and rebuild churn

- [ ] 3.1 Hoist Vico's default candlestick interpolator into `remember` (the default is a new
      instance per composition and is part of the layer's `remember` key).
- [ ] 3.2 Extract the shared chart style and a geometry helper both panes use.
- [ ] 3.3 Test that both panes produce the same `xSpacing` for the same width and count.

## 4. Native scroll, full model, window buckets

- [ ] 4.1 Render the full series and drive it with one `VicoScrollState` and one `VicoZoomState`
      shared by both hosts, with `xSnapStep = interval` and stick-to-end only when already at the end.
- [ ] 4.2 Publish the visible window rounded outward to 8 candles through `ExtraStore`, with the
      price and volume scales computed per bucket.
- [ ] 4.3 Replace the custom viewport transform with frame-coalesced scroll and zoom calls; keep the
      horizontal-versus-vertical gesture arbitration.
- [ ] 4.4 Delete `CandleViewport` and its tests.

## 5. Verification

- [x] 5.1 `./gradlew :app:testDebugUnitTest`
- [x] 5.2 `./gradlew :app:assembleDebug`
- [ ] 5.3 Manual Android pass: volume colours and bar/candle alignment at 5/30/120 candles and while
      panning, date labels on every interval and at two widths, interval switches, a live 1m tick,
      and the cached chart offline.
- [x] 5.4 Confirm no trading request is added and `canSubmitOrder` is unchanged.
