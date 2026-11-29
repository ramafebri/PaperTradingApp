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

- [x] 3.1 Hoist Vico's default candlestick interpolator into `remember` (the default is a new
      instance per composition and is part of the layer's `remember` key).
- [x] 3.2 Extract `ChartStyle` (bar width, spacing, axis width, components) and `ChartGeometry`
      (x spacing, content width, visible window, bucket indexes); both panes read the style.
- [x] 3.3 Test the geometry: zoom scales spacing and padding, the visible span is the plot width in
      candles, scroll 0/end land half a bar outside the first/last candle, and buckets round outward
      inside the series (`ChartGeometryTest`).

## 4. Native scroll, full model, window buckets

- [x] 4.1 Render the full series and drive it with one `VicoScrollState` and one `VicoZoomState`
      shared by both hosts (`CandleViewport`), with `xSnapStep = interval`, `Zoom.x` bounds, and
      stick-to-end only when the viewport was already at the end.
- [x] 4.2 Publish the visible window rounded outward to 8 candles through `ExtraStore`, with the
      price and volume scales computed per bucket (`ChartWindowPublisher`).
- [x] 4.3 Replace the custom viewport transform with Vico's own horizontal `scrollable` and pinch
      detection; the hand-written gesture router and `widthPx` math are gone.
- [x] 4.4 Delete `CandleViewport` (the item-slicing viewport) and its tests; `CandleViewport` now
      names the shared scroll/zoom holder instead.

## 5. Verification

- [x] 5.1 `./gradlew :app:testDebugUnitTest`
- [x] 5.2 `./gradlew :app:assembleDebug`
- [ ] 5.3 Manual Android pass: pan and pinch on both panes (nothing appears to move in steps, and a
      fling settles on a candle), the y axis rescales every eight candles of panning, the date
      labels keep covering the width while scrolling, interval switches start at the latest candle,
      a live 1m tick keeps the viewport pinned only when it was at the end, and dragging vertically
      on the chart still scrolls the page.
- [x] 5.4 Confirm no trading request is added and `canSubmitOrder` is unchanged.
