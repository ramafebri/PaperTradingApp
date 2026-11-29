# Proposal: Candle Chart Date-Axis Placement and Timestamps

## Why

The Android Market candle chart's date axis neither places labels nor prints dates the way the
Binance app does.

- Placement comes from a label count (2-4). On a 30-candle daily window that picks a 14-day step, so
  only two dates appear and the step has nothing to do with how much room a label actually needs.
- The step comes from a coarse ladder (days, weeks, then months) chosen by the visible span and a
  2-4 label count. A wide window gets a step chosen for calendar neatness rather than label room, and
  365/730-day steps are not whole weeks, so ticks drift off the candle grid.
- Daily, weekly and monthly labels print `Nov 16`, which names a day but not the instant. The tick is
  a UTC boundary while the text is formatted in the device zone, so west of UTC the label names the
  day before its candle.

Binance's chart spreads labels by pixel budget and prints full timestamps for daily and longer
candles. This change adopts both.

## What Changes

- One label every `stride` candles, with `stride = ceil((maxLabelWidth + 16 px) / xSpacing)`. Ticks
  are anchored to candle opens: epoch multiples for `1m`/`15m`/`1h`/`1d`, Monday 00:00 UTC for `1w`,
  and month starts 00:00 UTC for `1M`.
- `1d`, `1w` and `1M` labels become `yyyy-MM-dd HH:mm` in the device time zone. Intraday `1m`, `15m`
  and `1h` keep `HH:mm`.
- The calendar machinery is deleted: the label-count cap, day/week/month step ladders, 365/730-day
  steps and the year-change walk. The weekday and month-start anchors remain because `CandleValidator`
  accepts no other weekly or monthly open time.
- When no label fits the plot whole, the axis draws the single tick nearest its centre instead of
  falling back to the unfiltered list, so no label is clipped or overlapping.

## Out of Scope

- A UTC/local toggle. `DateAxisItemPlacer` already takes a `TimeZone`; exposing it as a setting is a
  later change.
- Intraday formats: `1m`, `15m` and `1h` keep `HH:mm`.
- The price pane, the viewport, `ChartSeries` x semantics, `ChartWindowPublisher`, `sharedLogic`
  and iOS.

## Success Criteria

- `1d`, `1w` and `1M` labels read `yyyy-MM-dd HH:mm`. On a UTC+7 device the 2026-11-16 00:00Z tick
  reads `2026-11-16 07:00`; on a UTC-4 device the same tick reads `2026-11-15 20:00`; both use the
  same x value.
- Every tick is a candle open: a multiple of the interval duration, a Monday 00:00 UTC for `1w`, or
  the 1st 00:00 UTC for `1M`.
- Adjacent labels are never closer than `maxLabelWidth + 16 px`, including a January-March `1M`
  window where February is only 28 days.
- 30 daily candles at ~33 px per candle with a ~150 px label get a 6-candle stride, so a `1d` label
  appears every 6 days.
- A 5-candle zoom still shows one whole label, never clipped and never overlapping.
- `:app:testDebugUnitTest` and `:app:assembleDebug` pass; no trading, session, persistence or
  network code is touched.
