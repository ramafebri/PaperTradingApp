# Proposal: Chart Loading Gate

## Why

Switching the candle chart's timeframe already shows a spinner (`chartLoading`), but the spinner
disappears before the new chart exists:

- The store clears `chartLoading` in the same update that publishes the last candle list, so the
  indicator is gone while the chart is still being built.
- Everything that turns those candles into a drawable chart ran during composition, on the main
  thread: `ChartSeries` walks up to 500 candles six times and converts every decimal value to a
  `Double`, the two Vico layer partials are built from those lists, and each published bucket's
  decimal price scale is computed inside the model transaction. The frame that does that work is
  the frame that stutters, after the spinner is already gone.
- On the tap itself `selectedInterval` changes while `candles` still belongs to the previous
  interval, so for a few milliseconds a series is built from one interval's candles under another
  interval's x step and date formats.

## What Changes

- A timeframe switch clears `candles` in the same update that selects the interval. A chart can no
  longer be built from the previous interval's data.
- A new `PreparedChart` carries the whole `ChartSeries`, both Vico layer partials, and the interval.
  `prepareChart` builds it as plain data; `prepareChartOffMain` runs it on `Dispatchers.Default`.
- `rememberChartPreparation` recomputes the payload when the candles or the interval change. A newer
  request cancels the older one, so only the selected interval's payload can land.
- `CandleChart` takes the prepared payload and builds nothing itself. It reports its first model
  transaction through `onFirstDraw`.
- `MarketScreen` keeps the indicator up until the payload for the selected interval has been
  prepared **and** drawn by the panes, then hides it. A failed load stops the indicator and shows
  `chartError` in the chart's space instead of spinning forever.
- Updates inside the same interval (a live 1m candle, a silent refresh repaint) never bring the
  indicator back: the drawn interval is what is compared, not the payload identity.

## Out of Scope

- Fetching, caching, parsing, and persistence. The store already runs on `Dispatchers.Default` and
  `SqlDelightCandleCacheStore` already hops off the main thread.
- The y-fit bucket math, the date axis, and the shared viewport. Unchanged.
- iOS: the chart is Android-only.

## Success Criteria

- Tapping an interval chip shows the indicator on the same frame and the chart only after the new
  interval's payload has been prepared off the main thread and drawn.
- The previous interval's chart is never visible once the indicator has gone.
- A live 1m candle repaints without flashing the indicator.
- Offline with a cached history still renders that history; offline without one shows the error, not
  an endless spinner.
- `:sharedLogic:testAndroidHostTest`, `:app:testDebugUnitTest`, and `:app:assembleDebug` pass; no
  trading behaviour or `canSubmitOrder` path is touched.
