# Implementation Tasks

Android display work with pure unit tests; the store change is one update. Stage 4 needs a manual
device pass.

## 1. Store: one interval at a time

- [x] 1.1 `selectInterval` clears `candles`, `chartCached`, and `chartError` together with
      `selectedInterval` and `chartLoading`, so the chart is never built from another interval's
      candles.
- [x] 1.2 Cover it in `TradingSessionStoreTest`: after the dispatch the chart is empty and loading;
      the cached list arrives while the refresh is still in flight; the refreshed list clears both
      `chartLoading` and `chartCached`.

## 2. Prepared payload off the main thread

- [x] 2.1 Add `ui/market/chart/PreparedChart`: the `ChartSeries`, both Vico layer partials, and the
      interval, built by `prepareChart` and run on `Dispatchers.Default` by `prepareChartOffMain`.
- [x] 2.2 Return `null` for an empty history so an empty chart stays a spinner or an error.
- [x] 2.3 Cover it in `PreparedChartTest`: empty input, candle times and x step preserved, and the
      payload publishes to both model producers.

## 3. Loading gate

- [x] 3.1 Add `ui/market/chart/ChartPreparation`: the payload, the interval that has been drawn, and
      `rememberChartPreparation`, which recomputes on candles or interval change and is cancelled by
      a newer request.
- [x] 3.2 Add `candleChartIsLoading`: loading while fetching, while the payload is missing or for
      another interval, and until it has been drawn; an error stops it; same-interval updates do not
      restart it.
- [x] 3.3 `CandleChart` takes the payload, builds nothing in composition, and reports its first
      model transaction through `onFirstDraw`.
- [x] 3.4 `MarketScreen` renders the panes only for the selected interval's payload, keeps the
      indicator up until that payload is drawn, and shows `chartError` when there is nothing to draw.
- [x] 3.5 Cover the gate in `ChartPreparationTest`.
- [x] 3.6 Update the previews: the chart preview prepares its payload in place, and a switching
      preview renders the indicator over a non-empty history.

## 4. Verification

- [x] 4.1 `./gradlew :sharedLogic:testAndroidHostTest`
- [x] 4.2 `./gradlew :app:testDebugUnitTest`
- [x] 4.3 `./gradlew :app:assembleDebug`
- [ ] 4.4 Manual Android pass: every interval switch shows the indicator and then the new chart with
      no previous-interval frame in between; rapid taps land on the last interval tapped; a live 1m
      candle repaints without flashing the indicator; panning and zooming still work after a switch;
      offline with a cached history renders it and offline without one shows the error.
- [ ] 4.5 Confirm no trading request is added and `canSubmitOrder` is unchanged.
