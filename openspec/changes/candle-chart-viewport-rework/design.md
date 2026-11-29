# Design: Candle Chart Viewport Rework

## Target shape

```text
candles (500, REST limit) + interval
  -> ChartSeries        built once per candles/interval
       x              = openTime epoch millis (Double), never a list index
       opening/closing/low/high/volume
       directions     resolved once per candle, keyed by open time
       xStep          = interval duration
  -> full model per pane (candlestick, column)
  -> one VicoScrollState + one VicoZoomState shared by both hosts
  -> ChartWindowPublisher
       visible window from scroll/zoom, rounded outward to 8 candles
       -> ChartWindow (a view over the series)
       -> priceScale and volumeScale published through ExtraStore
```

`ChartWindow` is therefore not the rendered slice: it is the bucket the y axes are fitted to. The
data lists in the Vico models are never rebuilt for a pan, and `ChartGeometry` mirrors the formulas
Vico uses so the publisher's window matches what the panes draw.

## Decisions

### x is candle time

Index x values made every lookup depend on where the window started. A bar's direction was read
from a list indexed by the visible position, so at the end of the history it silently missed; a
date label had to subtract `firstIndex` from the model x. Time removes both: a direction lookup is
by open time, a date label formats the x it is given, and dropping the oldest candle shifts the
history without shifting every other x.

`getXStep` is the interval duration rather than Vico's default (the gcd of neighbouring x deltas).
The default happens to equal the interval for a contiguous history but collapses to a smaller value
when a candle is missing, which compresses the rest of the series.

### The date axis must not add layer padding

Vico's `HorizontalAxis.updateLayerDimensions` turns `getFirstLabelValue`/`getLastLabelValue` into
`unscalableStartPadding`/`unscalableEndPadding` on the chart's layer dimensions, and
`Zoom.Content` scales by `(width - unscalablePadding) / contentWidth`. The price pane has no bottom
axis, so any padding on the volume pane makes that pane scale differently and shifts its bars.
Returning `null` for both values keeps the panes identical.

The cost is that a label centred on the plot's edge would be clipped, so `DateAxisItemPlacer`
drops ticks closer than half a label width to either edge (falling back to the unfiltered list when
that would leave fewer than two labels).

### Tick selection

`DateAxisTicks` picks a step from a small ladder, choosing the smallest step at or above the
interval duration that yields at most `maxLabels - 1` steps across the visible span, where
`maxLabels` comes from the plot width divided by the widest label. Ticks then sit on the data's own
grid:

- intraday: multiples of the step from the epoch (all ladder steps are whole hours or a divisor of
  one, so they coincide with candle opens);
- 1d/1w: UTC midnights, snapped to Mondays when the step is a whole number of weeks;
- 1M: month starts in UTC.

UTC is used for alignment, the device time zone for text. A tick and the candle it labels are the
same instant, so they always name the same local day.

Formats: `HH:mm` below 1d, `MMM d` for 1d/1w, `MMM yyyy` for 1M. The year is appended to the first
label and to any label whose year differs from the previous one, and only when the visible window
spans more than one year.

### Year context lives in the placer

`CartesianValueFormatter` sees one value at a time, so it cannot know whether a year changed.
`DateAxisItemPlacer` computes the label texts for the tick list it is about to draw and the
formatter reads them back by x. The pure part (`DateAxisTicks.labels`) is unit-tested; the cache is
a lookup table over its result.

## Rejected alternatives

- **Compose date row under the chart.** Needs its own pixel mapping and drifts on resize and RTL.
- **Keeping the aligned placer with a shorter label only.** Fixes the label count but keeps the
  unscalable padding, so the panes still measure differently.
- **Month/week ticks on a raw epoch grid.** Week steps that are multiples of 7 days would land on
  Thursdays (1970-01-01), three days off the Monday-open weekly candles.

## Vico 3.3.1 behaviours this relies on

- Ranges are recomputed only in `remember(chart, model)`; scroll and zoom never refit the y axis.
  Extras-only updates go through `CartesianChartModelProducer`'s cached-partials path, which copies
  the model with the new extras and recomputes ranges without rebuilding the data lists.
- `Zoom.Content` subtracts `unscalablePadding` before dividing.
- `HorizontalAxis` draws labels only from `getLabelValues`, and clips them to the axis line range.
- `CartesianChartHost` remembers the chart on `getXStep`, so the lambda must be remembered.
- A `VicoScrollState` and a `VicoZoomState` can be passed to more than one `CartesianChartHost`;
  each host calls `update` with its own layer dimensions, so the panes must measure identically.
- `Modifier.scrollable` with a horizontal orientation leaves vertical drags to a parent scroll
  container, and `xSnapStep` makes the fling settle on candle boundaries.
- One `VicoZoomState` emits each zoom compensation to every host collecting it; the compensation is
  a `Scroll.Absolute`, so applying it twice is a no-op.

## The window is computed, not read back

Vico exposes the visible range only inside its drawing context, so `ChartWindowPublisher` derives
the same window from `scrollState.value`, `zoomState.value`, the plot width and the bar metrics:
`xSpacing = (barWidth + gap) * zoom`, the start padding is half a bar times the zoom, and the content
width is the x range in steps times the spacing plus both paddings. `ChartGeometry` is that math,
tested on its own; a few pixels of error are absorbed by the outward-rounded bucket.
