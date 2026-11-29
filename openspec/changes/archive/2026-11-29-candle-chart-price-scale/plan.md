# Plan: Chart Price Scale (Y Axis)

## Overview

Own the value-axis scale instead of inheriting Vico's default one. The step, the bounds, and the
labels are now derived from the visible range in exact-decimal math, applied by both the candle
chart and the equity chart.

## Current state

- `MarketScreen` sliced the model to the visible candles so Vico's intrinsic range covered the
  viewport, and `PaddedPriceRange` padded that range by 4%; `EquityChart` used `PaddedEquityRange`.
- Neither chart passed a `VerticalAxis.ItemPlacer`, so Vico 3.3.1's
  `StepVerticalAxisItemPlacer` chose the step from the price magnitude,
  `10.0.pow(floor(log10(maxY)) - 1)`, not from the visible span.
- At BTC ≈ 59,500 that step is 1,000 USD. On 1m and 15m windows (spans of tens of dollars)
  `repeat((maxY - minY) / step)` ran zero times, so `getSimpleLabelValues` emitted only `minY`:
  one label at the bottom edge and no horizontal guidelines. The 1d window looked correct only
  because its ~27,000 span is a multiple of 1,000, which let Vico multiply the step to 3,000.
- The equity chart carried the same latent defect: a 10,000 USD account with a few-hundred-dollar
  swing also resolved to a 1,000 step.

## Implementation

### 1. `PriceAxisScale` in `sharedLogic`

`domain/math/PriceAxisScale.kt`:

- `priceAxisScale(low, high, targetTicks = 6, minimum = null)` returns `min`, `max`, `step`, and
  `decimals`.
- The span is floored at 0.01% of the value (and at 0.01) so a flat window still scales, padded by
  4% on both sides, then widened outward to the nearest multiples of the step.
- The step is the smallest value in `{1, 2, 2.5, 5} × 10ⁿ` that is at least
  `paddedSpan / targetTicks`. Full steps keep 3–8 labels for any span, and the step only grows with
  the span.
- Snapping outward guarantees values never reach an axis edge and keeps the axis steady while
  values move inside one step. Because the padded bound is strict, the snapped bound is always
  strictly outside it.
- `decimals` is the smallest precision that prints a step exactly, so `2.5` reports one decimal and
  `5,000` reports none.
- `minimum = Decimal.ZERO` keeps the equity axis from going below zero, as the previous equity
  range did. Zero is a multiple of every step, so the bound stays round.

It sits in `sharedLogic` because it is exact-decimal math over `Decimal`, whose value is `internal`
to that module, and because it is shared presentation math that iOS can reuse.

### 2. One published scale drives range and labels

`app/.../ui/shared/ChartPriceScale.kt`:

- `VicoPriceScale` holds the scale in `Double`s for Vico, converted once per model.
- Each chart publishes it in the model transaction's `ExtraStore`
  (`extras { putChartPriceScale(...) }`).
- `SnappedPriceRange` returns the published bounds; without them (first frame) it falls back to
  the previous padded range.
- `rememberPriceStepPlacer()` returns `VerticalAxis.ItemPlacer.step(step = { ... })` reading the
  published step.

Vico still multiplies the step for label-height overlap, and keeps its margins, tick shift, and
cache. Only the magnitude-based default step is replaced, so no Vico internals are reimplemented.

### 3. Charts

- `MarketScreen`: `ChartData` computes the scale from the visible candles' low/high; the
  transaction publishes it; the layer uses `SnappedPriceRange`; the end axis uses the step placer.
  `PaddedPriceRange` and its constants are gone. Prices keep two decimals, matching the rest of the
  UI.
- `EquityChart`: `EquityChartData` keeps `Decimal` values and the scale (with `minimum = ZERO`);
  the axis uses `SnappedPriceRange` and the step placer, and formats labels with the scale's
  `decimals`. The compact `$10.0 K` formatter is gone because it printed identical labels for the
  new round steps; labels are now grouped USD values (`$9,800`, `$10,000`).

## Verification

- `:sharedLogic:testAndroidHostTest` (8 new `PriceAxisScaleTest` cases): step from the span, the
  reported 1m/15m windows, a daily window, 3–8 ticks across a span/level matrix, nice mantissas,
  flat windows, monotonic steps, precision, and the zero floor.
- `:app:testDebugUnitTest` (3 `SnappedPriceRangeTest` cases): published bounds win, the first
  frame is padded, a flat first frame still gets a range.
- `:app:assembleDebug` and `detekt` (report-only) pass.

## Risks

- Axis labels change on every chart: expected, and the point of the change.
- Snapping leaves up to one step of slack at an edge. Snapping to a half-step would halve it while
  keeping labels round.
- Unverified on device in this change: the interval, pan, pinch, offline, and flat-window passes
  need a run on an emulator or phone.
