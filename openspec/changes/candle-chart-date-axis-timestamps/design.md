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
budget      = maxLabelWidth + LABEL_GAP_PX        // 16 px
stride      = ceil(budget / xSpacing)             // in candles, at least 1
```

`DateAxisTicks.strideCandles(budgetPx, spacingPx)` is the pure part; the placer owns the Vico
measurements. Deleting the count cap means a wide plot simply gets more labels and a narrow one
fewer, with no special cases.

At phone width a 30-candle daily window has ~33 px between candles, so a ~150 px label gives
`166 / 33 = 5.03` and a stride of 6: one `1d` label every 6 days.

## Anchoring

The x values are the epoch multiples of `stride * interval.durationMillis` that fall inside the
visible range:

```text
step  = stride * interval.durationMillis
first = ceilDiv(visibleStart, step) * step
```

Binance aligns `openTime` to a multiple of the interval, so for `1m`, `15m`, `1h` and `1d` this is
exactly the candle-open grid. `1w` and `1M` carry nominal durations (7 days and 30 days) while
Binance opens weekly candles on Monday 00:00 UTC and monthly candles on the 1st, so on those two
intervals a tick can fall between candle opens. Aligning them would mean reinstating the calendar
machinery this change removes, so the epoch grid is used as specified; tests pin their spacing, not
their candle alignment.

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

- UTC+7 and UTC-4 render the same tick at `2026-11-16 07:00` and `2026-11-15 20:00` with identical x
  values.
- Adjacent labels keep at least the pixel budget apart across wide and narrow plots.
- 30 daily candles at ~33 px per candle and a ~150 px label give stride 6 and 6-day spacing.
- A 5-candle window still produces one whole, unclipped label.
- Every interval produces at least two labels on a wide plot and at least one on a narrow one.
- `formatText` uses `HH:mm` intraday and `yyyy-MM-dd HH:mm` from `1d` up.
- `nearestTick` stays on the stride grid and within half a step of the requested instant.
