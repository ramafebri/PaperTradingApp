# Tasks: Candle Chart Date-Axis Placement and Timestamps

## 1. Tick placement

- [x] 1.1 Replace `maxLabels`/`MAX_LABELS` and `maxLabels(...)` with
      `strideCandles(budgetPx, spacingPx)`, the ceiling of the budget over the x spacing.
- [x] 1.2 Replace the step ladders and `ticks(...)` with `labels(...)` on epoch multiples of
      `stride * interval.durationMillis`; delete `subDayStep`, `dayStep`, `monthTicks`,
      `monthIndexOf`, `monthStartMillis`, `mondayIndexOf`, the three step arrays and `yearOf`.
- [x] 1.3 `DateAxisItemPlacer.getLabelValues`: take the budget from `maxLabelWidth +
      LABEL_GAP_PX` and `layerDimensions.xSpacing`, then pass the stride down.
- [x] 1.4 Edge rule: when the whole-label filter leaves nothing, draw the single stride-grid tick
      nearest the plot centre instead of the unfiltered list.
- [x] 1.5 `getWidthMeasurementLabelValues`: return one representative value, the end of the full
      range.
- [x] 1.6 Keep `getStartLayerMargin`/`getEndLayerMargin` at `0f` and `getFirstLabelValue`/
      `getLastLabelValue` at `null` so the volume pane keeps the price pane's scaling.

## 2. Label text

- [x] 2.1 `formatText`: `yyyy-MM-dd HH:mm` for `1d`, `1w`, `1M`; keep `HH:mm` for `1m`, `15m`,
      `1h`. Remove `includeYear`.
- [x] 2.2 Keep the placer's label cache keyed by x, with a direct `formatText` fallback.

## 3. Tests

- [x] 3.1 `aDailyTickNamesTheSameInstantInEveryZone`: UTC+7 reads `2026-11-16 07:00`, UTC-4 reads
      `2026-11-15 20:00`, x values identical.
- [x] 3.2 `eachIntervalUsesItsOwnFormat`: `HH:mm` intraday, `yyyy-MM-dd HH:mm` from `1d` up.
- [x] 3.3 `aThirtyDayPlotLabelsEverySixthDay`: ~33 px spacing and a ~150 px label give stride 6 and
      6-day gaps.
- [x] 3.4 `aFiveCandleWindowStillShowsOneWholeLabel`: one unclipped label at ~70 px per candle.
- [x] 3.5 `everyIntervalLabelsAWidePlotMoreThanOnce` and `everyIntervalStillLabelsANarrowPlot`:
      density and spacing for all six intervals; `assertSpaced` checks against the pixel budget.
- [x] 3.6 `theStrideIsTheCeilingOfTheBudgetOverTheSpacing` and
      `theFallbackTickSitsOnTheStrideGridNearTheCentre` pin the pure helpers.

## 4. Verification

- [x] 4.1 `.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug`
- [ ] 4.2 Manual (device, UTC+7): `1d`/`1w`/`1M` labels read `07:00`; zoom 5-120 candles with no
      clipped or overlapping label; a month and a year change both read correctly.
- [x] 4.3 AGENTS.md `Common pitfalls`: note the stride rule, the full timestamp and the reason the
      calendar machinery is gone.
