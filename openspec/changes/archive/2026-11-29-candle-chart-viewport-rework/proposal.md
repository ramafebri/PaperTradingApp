# Proposal: Candle Chart Viewport Rework

## Why

The Android Market screen's candle chart has three visible defects that share one cause: the
viewport is treated as data.

- Volume bars are grey. `CandleVolumeColumns` indexed a window-local direction list with the model's
  absolute candle index, so once the viewport was not at the very start of the history every lookup
  missed and the bars fell back to neutral.
- The volume bars do not line up with the candles. The volume pane's bottom axis reserved half a
  date label as unscalable layer padding, and `Zoom.Content` subtracts that padding before scaling,
  so the delivery pane measured a different x spacing from the price pane.
- The date axis covers only part of the plot. The default aligned item placer derives its step from
  one label's pixel width and walks forward from the visible start, so a `yyyy-MM-dd HH:mm` label
  costs about sixteen candles and a 30-candle window gets two labels on the left.
- Panning steps whole candles and lags. The viewport is quantized with `roundToInt` and re-sliced
  into a new model on every pointer event, which rebuilds the chart data, two Vico models, and (via
  a fresh default candlestick interpolator) the chart graph itself.

## What Changes

- Chart x values become candle `openTime` epoch milliseconds instead of list indexes. A new
  `ChartSeries` owns the whole history, and the visible slice is a `ChartWindow` view over it.
- Volume bar colour comes from a timestamp lookup on the series, so it cannot be offset by the
  visible window.
- The date axis gets its own calendar-aligned item placer and short per-interval formats. It reports
  no first or last label value, so it adds no unscalable layer padding, and both panes therefore
  measure identically.
- Both charts pass `getXStep = ChartSeries.xStep` (the interval duration) so a missing candle leaves
  a gap instead of compressing the series.

## Out of Scope

- Replacing the sliced-model viewport with Vico's native scroll, and publishing a rounded visible
  window for the y-axis fit. That is the planned follow-up (stages 3-5 of the design) and needs a
  device pass first.
- iOS: the chart is Android-only.
- Any `sharedLogic`, trading, persistence, or network change. This is display code.

## Success Criteria

- Every volume bar is drawn in its candle's colour at any scroll position, including the end of the
  history.
- Volume bars are the same width as the candle bodies and sit under them, because both panes have
  identical layer padding and the same x step.
- The date axis places two to four labels spread across the visible plot on 1m, 15m, 1h, 1d, 1w and
  1M, and no label is clipped at an edge.
- A missing candle leaves a gap in the chart rather than compressing the candles after it.
- `:app:testDebugUnitTest` and `:app:assembleDebug` pass; no trading behaviour or `canSubmitOrder`
  path is touched.
