# Proposal: Candle Chart Date-Axis Placement and Timestamps

## Why

The Android Market candle chart's date axis neither places labels nor prints dates the way the
Binance app does.

- Placement comes from a label count (2-4). On a 30-candle daily window that picks a 14-day step, so
  only two dates appear and the step has nothing to do with how much room a label actually needs.
- The day ladder, Monday snapping, month-start preference and 365/730-day steps exist only to keep
  ticks on calendar boundaries. The result is hard to predict, and a window wider than a year drifts
  off the calendar.
- Daily, weekly and monthly labels print `Nov 16`, which names a day but not the instant. The tick is
  a UTC boundary while the text is formatted in the device zone, so west of UTC the label names the
  day before its candle.

Binance's chart spreads labels by pixel budget and prints full timestamps for daily and longer
candles. This change adopts both.

## What Changes

- One label every `stride` candles, with `stride = ceil((maxLabelWidth + 16 px) / xSpacing)` and
  ticks on epoch multiples of `stride * interval.durationMillis`.
- `1d`, `1w` and `1M` labels become `yyyy-MM-dd HH:mm` in the device time zone. Intraday `1m`, `15m`
  and `1h` keep `HH:mm`.
- The calendar machinery is deleted: the label-count cap, day/week/month step ladders, Monday
  snapping, month-start preference, 365/730-day steps and the year-change walk.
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
- Adjacent labels are never closer than `maxLabelWidth + 16 px`.
- 30 daily candles at ~33 px per candle with a ~150 px label get a 6-candle stride, so a `1d` label
  appears every 6 days.
- A 5-candle zoom still shows one whole label, never clipped and never overlapping.
- `:app:testDebugUnitTest` and `:app:assembleDebug` pass; no trading, session, persistence or
  network code is touched.
