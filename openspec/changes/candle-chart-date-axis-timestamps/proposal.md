# Proposal: Candle Chart Date-Axis Timestamps

## Why

The date axis names a day but never says which instant it means.

- Ticks sit on Binance's UTC day starts while the text is formatted in the device zone, so west of
  UTC a label names the day **before** its candle. On a UTC-4 device the Nov 16 candle is labelled
  `Nov 15`. The current build only looks right because this device is east of UTC (UTC+7).
- The step comes from a label count (2-4). With 30 candles that picks 14 days, which then lands on
  dates that mean nothing to a reader (`Nov 2`, `Nov 16`) and drops the third label that would have
  fitted at the right edge.
- The day ladder runs to 365 and 730 days, and neither is a whole number of weeks, so very wide
  windows drift off the calendar: ticks stop falling on Mondays and start stepping a day per month.

## What Changes

- `1d`, `1w` and `1M` labels become `yyyy-MM-dd HH:mm` in the display zone: the text, the tick
  position, and the candle all describe the same instant. This is the format the Binance app uses;
  the time is what keeps a boundary that is not local midnight unambiguous.
- Tick selection becomes pixel-budgeted: the smallest calendar step whose on-screen width fits one
  label plus a gap, instead of "two to four labels". `1d` uses day and week steps anchored to UTC
  midnight and Mondays; long ranges fall back to month starts.
- Day steps stop at 365 days; beyond that the axis uses month steps, so a tick can always land on a
  calendar boundary.
- A label is drawn whole or not at all; if the edge filter leaves none, the tick nearest the plot
  centre is drawn alone.

## Out of Scope

- A UTC/local toggle. `DateAxisItemPlacer` already takes a `TimeZone`; exposing it as a setting is a
  later change.
- Intraday formats: `1m`, `15m` and `1h` keep `HH:mm`, which is already local and already aligned.
- The price axis, the viewport, the y-fit bucket, the volume pane, and iOS (the chart is
  Android-only).

## Success Criteria

- `1d`, `1w` and `1M` labels read `yyyy-MM-dd HH:mm` and always render the display zone's view of the
  tick instant, so a label cannot disagree with the candle under it.
- On a UTC+7 device a Nov 16 daily tick reads `2026-11-16 07:00`; on a UTC-4 device the same tick
  reads `2026-11-15 20:00`. Both are correct and both sit on the Nov 16 candle.
- A 30-candle `1d` window at phone width gets four or five labels on a 7-day step; the 5-candle max
  zoom keeps at least one, never clipped and never overlapping.
- `:app:testDebugUnitTest` and `:app:assembleDebug` pass; no trading, session, persistence or network
  code is touched.
