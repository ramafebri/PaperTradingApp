# Tasks: Candle Chart Date-Axis Placement and Timestamps

## 1. Tick placement

- [x] 1.1 Replace `maxLabels`/`MAX_LABELS` and `maxLabels(...)` with
      `strideCandles(budgetPx, spacingPx, interval)`, the ceiling of the budget over the x spacing,
      widened by 30/28 for `1M` so a 28-day February cannot overlap its neighbour.
- [x] 1.2 Replace the step ladders and `ticks(...)` with `labels(...)`. The anchor follows the
      candles: epoch multiples of `stride * interval.durationMillis` for `1m`/`15m`/`1h`/`1d`,
      Monday 00:00 UTC every `stride` weeks for `1w`, and the 1st 00:00 UTC every `stride` months for
      `1M`. Delete `subDayStep`, `dayStep`, the three step arrays, `yearOf` and the label count.
- [x] 1.3 `DateAxisItemPlacer.getLabelValues`: take the budget from `maxLabelWidth +
      LABEL_GAP_PX` and `layerDimensions.xSpacing`, then pass the interval and stride down.
- [x] 1.4 Edge rule: when the whole-label filter leaves nothing, draw the single grid tick nearest
      the plot centre instead of the unfiltered list.
- [x] 1.5 `getWidthMeasurementLabelValues`: return one representative value, the end of the full
      range.
- [x] 1.6 Keep `getStartLayerMargin`/`getEndLayerMargin` at `0f` and `getFirstLabelValue`/
      `getLastLabelValue` at `null` so the volume pane keeps the price pane's scaling.
- [x] 1.7 `nearestTick` mirrors each interval's anchor (epoch, Monday, or month start) so the
      fallback can only land on a candle open.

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
      density and spacing for all six intervals; `assertSpaced` compares each gap's real millisecond
      span against the nominal interval duration.
- [x] 3.6 `theStrideIsTheCeilingOfTheBudgetOverTheSpacing` and
      `theFallbackTickSitsOnTheStrideGridNearTheCentre` pin the pure helpers.
- [x] 3.7 `everyTickIsACandleOpen`: all six intervals, a grid built from `CandleValidator`'s rules
      at strides 1-3 and several window offsets; every tick must be in that grid.
- [x] 3.8 `weeklyTicksAreMondays` and `monthlyTicksAreMonthStarts` assert the calendar anchors.
- [x] 3.9 `aFebruaryMonthlyWindowKeepsLabelsApart`: a January-March `1M` window at stride 1 keeps
      neighbouring labels at least `maxLabelWidth` apart despite February's 28 days; the stride test
      also pins the 30/28 budget widening.
- [x] 3.10 `theFallbackTickSitsOnTheSameGrid` checks `nearestTick` against each interval's candle
      grid.

## 4. Verification

- [x] 4.1 `.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug`
- [ ] 4.2 Manual (device, UTC+7): `1d`/`1w`/`1M` labels read `07:00`; zoom 5-120 candles with no
      clipped or overlapping label; a month and a year change both read correctly.
- [x] 4.3 AGENTS.md `Common pitfalls`: note the stride rule, the calendar anchors, the month budget
      widening and the full timestamp.
