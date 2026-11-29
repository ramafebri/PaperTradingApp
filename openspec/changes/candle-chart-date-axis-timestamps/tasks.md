# Tasks: Candle Chart Date-Axis Timestamps

## 1. Tick selection

- [ ] 1.1 Replace `maxLabels`/`MAX_LABELS` in `DateAxisTicks` with a `barsPerLabel` budget (a
      `Double`, so a partially visible step still rounds up) and delete `maxLabels(...)`.
- [ ] 1.2 Unify the three step pickers into one ladder keyed by interval: `1d` days then months,
      `1w` weeks, `1M` months, intraday minutes/hours. Remove `365` and `730` from the day ladder.
- [ ] 1.3 Anchor by step: whole days at UTC midnight, week multiples on Mondays, month steps on the
      1st at 00:00 UTC. Keep the existing `dayTicks`/`monthTicks` maths, moved behind the ladder.
- [ ] 1.4 `DateAxisItemPlacer.getLabelValues`: compute `barsPerLabel = ceil((maxLabelWidth +
      LABEL_GAP_PX) / xSpacing)` and pass it down; drop the `maxLabels` call.
- [ ] 1.5 Edge rule: when the whole-label filter leaves nothing, draw the tick nearest the plot
      centre instead of the unfiltered list, so two edge labels never overlap.
- [ ] 1.6 `getWidthMeasurementLabelValues`: return one value (the end of the full range) instead of a
      `MAX_LABELS` tick list.

## 2. Label text

- [ ] 2.1 `formatText`: `yyyy-MM-dd HH:mm` for `1d`, `1w`, `1M`; keep `HH:mm` for intraday. Remove
      `includeYear` and the year walk in `labels`.
- [ ] 2.2 Update `DateAxisItemPlacer.format` for the new signature and keep its cache keyed by x.

## 3. Tests

- [ ] 3.1 `eachIntervalUsesItsOwnShortFormat` asserts `2026-11-16 07:00` style text and `HH:mm`.
- [ ] 3.2 `theDisplayZoneChangesTheTextButNotTheTicks`: UTC+7 reads `2026-11-16 07:00`, UTC-4 reads
      `2026-11-15 20:00`, x values identical.
- [ ] 3.3 New: 30 daily candles at phone width pick a 7-day step on Mondays.
- [ ] 3.4 New: a multi-year daily range picks month steps on the 1st; no tick uses a 365-day step.
- [ ] 3.5 Rewrite `aNarrowPlotGetsFewerLabelsThanAWideOne` for the pixel budget; keep
      `dailyTicksSitOnUtcMondays` and add a non-Monday-aligned even-day step case.

## 4. Verification

- [ ] 4.1 `./gradlew :app:testDebugUnitTest :app:assembleDebug`
- [ ] 4.2 Manual (device, UTC+7): `1d` labels read `07:00`; `1w` reads `Monday 07:00`; `1M` reads
      `1st 07:00`; zoom 5-120 candles with no clipped or overlapping label; a month change and a
      year change both read correctly.
- [ ] 4.3 AGENTS.md `Common pitfalls`: note that a tick on a UTC boundary must be formatted in the
      zone the text claims, and that a daily label keeps its time so a west-of-UTC device cannot
      name the previous day.
