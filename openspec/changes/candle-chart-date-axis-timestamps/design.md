# Design: Candle Chart Date-Axis Timestamps

## The invariant

A tick marks a candle's open time; its text is that instant rendered in one zone. Both come from
the same epoch millisecond value, so the two can never disagree about the day as long as the zone is
the same one used for the text.

That is the whole fix for the west-of-UTC defect: today the position is UTC and the text is local,
which is two zones for one instant. Keeping the position on the UTC boundary and formatting it in
the display zone is consistent, because the printed time says which instant it is. `2026-11-15
20:00` under the Nov 16 candle is correct: it is the same moment, named in New York.

## Format

| Interval | Text | Example (UTC+7) |
| --- | --- | --- |
| `1m`, `15m`, `1h` | `HH:mm` | `07:00` |
| `1d`, `1w`, `1M` | `yyyy-MM-dd HH:mm` | `2026-11-16 07:00` |

The time is always printed for `1d` and above, including when the device is at UTC+0. A uniform
width is what the pixel budget below needs, and a conditional suffix would make the axis width jump
when the zone changes.

Year handling disappears: `yyyy` covers the first label and every year change, so the `includeYear`
parameter and its `previousYear` walk are removed.

## Pixel budget instead of a label count

Vico hands the placer the label width it must fit (`maxLabelWidth`) and the x spacing
(`layerDimensions.xSpacing`, pixels per bar). One label needs

```text
minStepPx   = maxLabelWidth + LABEL_GAP_PX        // 16 px gap, as today
barsPerLabel = ceil(minStepPx / xSpacing)
step        = smallest ladder step >= barsPerLabel bars
```

This is the rule every exchange-side renderer uses, and it is measurable on the Binance app
screenshots: a 30-day window at ~9 px/bar with a ~120 px label gives a 13-bar step; max zoom at
~46 px/bar with a ~145 px label gives a 4-bar step. Neither is a calendar class, which is why that
app prints `Nov 5`, `Nov 18`, `Nov 22`, `Nov 26`. This app keeps the calendar anchoring and takes
only the spacing rule.

At phone width (plot ~360 dp, 30 candles) the bar spacing is ~33 px, so a 150 px daily label gives
`barsPerLabel = 5` and the ladder picks 7 days: the axis lands on Mondays, four or five of them.

## Ladder and anchoring

| Interval | Steps (in bars) | Anchor |
| --- | --- | --- |
| `1d` | 1, 2, 3, 7, 14, 28, 56, 91, 182, 365 days | UTC midnight; 7-day multiples snap to Monday |
| `1d` (past a year) | 1, 2, 3, 6, 12, 24, 36, 60 months | 1st of month, 00:00 UTC |
| `1w` | 1, 2, 4, 8, 13, 26, 52 weeks | Monday 00:00 UTC |
| `1M` | 1, 2, 3, 6, 12, 24, 36 months | 1st of month, 00:00 UTC |
| `1m`, `15m`, `1h` | existing minute/hour ladder | whole minutes/hours |

Two rules change from today:

- `365` and `730` day steps are removed from the day ladder. They are not week multiples, so they
  take the "epoch multiple" branch in `dayTicks` and drift off the calendar. Ranges that wide are
  better served by month starts, which the `1d` interval now reaches for.
- The ladder is chosen by `barsPerLabel` rather than by a label count, so a wide plot gets more
  labels and a narrow one gets fewer without a special case.

## Edges

A tick whose text would be clipped is dropped, as today (`px >= halfLabelWidth && px <= plotWidth -
halfLabelWidth`), because the placer cannot reserve layer padding without breaking pane alignment.
The fallback changes: if the filter leaves nothing (a 5-candle window with a 16-character label can
hold one label at most, and it may sit off-centre), draw the single tick nearest the plot centre
rather than the whole unfiltered list. One centred label is readable; two overlapping edge labels
are not.

## Width measurement

`getWidthMeasurementLabelValues` currently formats the full range with `MAX_LABELS` to measure the
axis. Every `1d`/`1w`/`1M` label now has the same width, so one value is enough: return the end of
the full range. That keeps the axis height decision from depending on a tick list the visible range
may not produce.

## Acknowledged cost

A 16-character label is about 140 px, so at max zoom the axis shows two labels where `Nov 16` would
show four, and the visible dates step by days rather than by weeks when zoomed in tight. This is the
Binance behaviour that was chosen, and it buys an axis that cannot name the wrong day. The
alternative (short UTC dates with `Nov` rollover at month starts) stays a single change to
`formatText` if this is revisited later.

## Testing

`DateAxisTicksTest` keeps its role as the pure test of the tick list and changes to:

- `eachIntervalUsesItsOwnShortFormat` asserts the new `yyyy-MM-dd HH:mm` text and `HH:mm` for
  intraday.
- `theDisplayZoneChangesTheTextButNotTheTicks` becomes the regression test for this change: UTC+7
  reads `2026-11-16 07:00`, UTC-4 reads `2026-11-15 20:00`, and both lists have identical x values.
- New: a 30-candle `1d` window at phone width yields a 7-day step with ticks on Mondays.
- New: a long `1d` range falls to month steps on the 1st, and no step is 365 days.
- `aNarrowPlotGetsFewerLabelsThanAWideOne` is rewritten for the pixel budget.
- `dailyTicksSitOnUtcMondays` keeps its 90-day case (now a 28-day step) and gains a case for a
  2-day step that is not Monday-aligned, to pin down that the anchor follows the step.
