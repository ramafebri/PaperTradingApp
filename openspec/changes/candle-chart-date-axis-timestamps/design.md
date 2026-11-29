# Design: Candle Chart Date-Axis Placement and Timestamps

## Format

| Interval | Text | Example (UTC+7) |
| --- | --- | --- |
| `1m`, `15m`, `1h` | `HH:mm` | `07:00` |
| `1d`, `1w`, `1M` | `yyyy-MM-dd HH:mm` | `2026-11-16 07:00` |

The time is printed for `1d` and above even when the device sits at UTC+0. A uniform width is what
the stride budget needs, and the time is what keeps a boundary that is not local midnight
unambiguous. `yyyy` covers the first label and every year change, so `includeYear` and its
`previousYear` walk disappear.

A tick's text is always its own instant rendered in the display zone. On a UTC-4 device the
2026-11-16 00:00Z tick reads `2026-11-15 20:00`: it names the same moment the Nov 16 candle opened,
which is not the same thing as naming the local day.

## Stride

Vico hands the placer the width one label needs (`maxLabelWidth`) and the current x spacing
(`layerDimensions.xSpacing`, pixels per candle):

```text
budget          = maxLabelWidth + LABEL_GAP_PX        // 16 px
effectiveBudget = budget * 30/28 for 1M, else budget
stride          = ceil(effectiveBudget / xSpacing)     // in candles, at least 1
```

`DateAxisTicks.strideCandles(budgetPx, spacingPx, interval)` is the pure part; the placer owns the
Vico measurements. Deleting the count cap means a wide plot simply gets more labels and a narrow one
fewer, with no special cases.

The month widening is the one clamp. A `1M` bar is measured by its nominal 30-day `xStep`, but a
one-month gap can be only 28 days, so its pixels shrink to 28/30 of the spacing. Widening the budget
by 30/28 makes `stride * spacing` cover the shortest possible month run; the direct stride-1 test
still shows that even a February gap keeps the labels themselves from touching.

At phone width a 30-candle daily window has ~33 px between candles, so a ~150 px label gives
`166 / 33 = 5.03` and a stride of 6: one `1d` label every 6 days.

## Anchoring

Every tick must be a candle open time. `CandleValidator` is the authority: it rejects a weekly candle
that does not open on Monday 00:00 UTC and a monthly candle that does not open on the 1st 00:00 UTC,
while the remaining intervals must open on a multiple of their duration.

- `1m`, `15m`, `1h`, `1d`: epoch multiples of `stride * interval.durationMillis`.
  `first = ceilDiv(visibleStart, step) * step`.
- `1w`: the Monday grid. With `day = floorDiv(millis, DAY)` and `week = floorDiv(day + 3, 7)`
  (1970-01-01 is a Thursday, so week 0's Monday is epoch day -3),
  `firstWeek = ceilDiv(week(visibleStart), stride) * stride`, the first tick is
  `firstWeek * 7 - 3` days, and the step is `stride * 7` days.
- `1M`: the month-start grid. With
  `month = utcYear * 12 + (utcMonth - 1)` (zero-based), the first tick is
  `ceilDiv(month(visibleStart), stride) * stride`, stepped by `stride` months and converted to
  00:00 UTC on the 1st.

`DateAxisTicks.nearestTick` mirrors the same branch per interval, so the placer's single-label
fallback can only land on a candle open as well. The `Interval.isCalendarBased` flag chooses between
the calendar grids and the epoch grid; no step ladder returns.

## Edges

A tick whose text would be clipped is dropped, as before, using
`px >= halfLabelWidth && px <= plotWidth - halfLabelWidth`. The placer still must not reserve layer
padding: `getStartLayerMargin` and `getEndLayerMargin` stay `0f`, and `getFirstLabelValue` /
`getLastLabelValue` stay `null`, because Vico turns them into padding that shifts the volume pane
relative to the price pane.

If the whole-label filter leaves nothing, the placer draws one tick: the stride-grid value nearest
the window's centre (`DateAxisTicks.nearestTick`). One centred label is readable; two overlapping
edge labels are not.

## Width measurement

Every `1d`/`1w`/`1M` label now has the same `yyyy-MM-dd HH:mm` width, and every intraday label the
same `HH:mm` width, so one representative value is enough.
`getWidthMeasurementLabelValues` returns `fullXRange.endInclusive`.

## Testing

`DateAxisTicksTest` covers the pure rules:

- `everyTickIsACandleOpen`: for all six intervals, a grid built the way `CandleValidator` defines it
  (epoch multiples, Mondays, or month starts) is checked at strides 1-3 and several window offsets;
  every returned tick must be in the grid. This fails against epoch anchoring for `1w` and `1M`.
- `weeklyTicksAreMondays` and `monthlyTicksAreMonthStarts` assert the day of week and day of month.
- A January-March `1M` window at stride 1 keeps neighbouring labels at least `maxLabelWidth` apart;
  the January-to-February and February-to-March gaps use their real 31- and 28-day spans.
- UTC+7 and UTC-4 render the same tick at `2026-11-16 07:00` and `2026-11-15 20:00` with identical x
  values.
- Adjacent labels keep at least the pixel budget apart across wide and narrow plots; the helper
  compares each gap by its real millisecond span against the nominal interval duration, so the
  month grid's 28-31-day steps are measured as they render.
- 30 daily candles at ~33 px per candle and a ~150 px label give stride 6 and 6-day spacing.
- A 5-candle window still produces one whole, unclipped label.
- Every interval produces at least two labels on a wide plot and at least one on a narrow one.
- `formatText` uses `HH:mm` intraday and `yyyy-MM-dd HH:mm` from `1d` up.
- `nearestTick` stays on each interval's grid and within half a step of the requested instant.
