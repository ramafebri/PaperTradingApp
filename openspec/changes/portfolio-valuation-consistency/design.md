# Design: Portfolio Valuation Consistency

## State model

Two price fields with different lifetimes, so execution and display cannot share a stale snapshot:

- `livePrice: PriceSnapshot?` — the snapshot from the current connected session, only while it is
  fresh (10 s monotonic threshold). Nulled on disconnect, background, reconnect, and freshness
  expiry. Read by `ExecutionEligibility`, the market/trade screens, and the equity series.
- `displayQuote: ValuationQuote?` — the last observed price and its `receivedAt`, kept in memory for
  valuation display. Never read by execution.
- `priceAvailability` — computed from the two: `livePrice != null` → `LIVE`, otherwise
  `displayQuote != null` → `STALE`, otherwise `UNAVAILABLE`.

`PriceAvailability` stays in the public state as a computed `val`, so callers read the same name
without an assignment site that can be written in the wrong order.

## Valuation

```kotlin
data class ValuationQuote(val price: Decimal, val asOf: Instant)

sealed interface Valuation {
    val total: Decimal?
    val unrealizedPnl: Decimal?
    data class Live(...) : Valuation
    data class Stale(..., val asOf: Instant) : Valuation
    data class CashOnly(...) : Valuation   // unrealizedPnl = 0
    data object Unavailable : Valuation
}
```

`PortfolioAccounting.valuation(wallet, quote, live)`:

1. `wallet.totalBtc.isZero()` → `CashOnly(wallet.totalUsd)`. The value is exact, not an estimate;
   unrealized PnL is zero, matching the existing "no open position" rule.
2. `quote == null` → `Unavailable`.
3. `live` → `Live(totalUsd + totalBtc × price, totalBtc × price − totalCostBasis)`.
4. otherwise → the same amounts with `asOf = quote.asOf`, as `Stale`.

`totalUsd` and `totalBtc` already include limit-order reservations, so reservation neutrality is
preserved. No new division is introduced.

## Single derivation

`Portfolio` loses its duplicate `wallet` reference and the two flags:

```kotlin
data class Portfolio(val averageEntry: Decimal, val valuation: Valuation)
```

`session/PortfolioProjection.kt` holds `AppUiState.withDerivedPortfolio()`. Every store mutation
goes through one private `update { ... }` that applies it. `TradingSessionStore` no longer passes a
price to a helper, and the old ordering hazard disappears: `priceAvailability` is computed from the
state after the copy, not from `mutableState.value` during it.

## Why the display quote is separate

`ExecutionEligibility` derives both its session and its snapshot from `state.lastPrice` in the
Android and iOS factories and the test harness. If the last quote were retained there after a
disconnect, the two lambdas would still agree and a snapshot younger than 10 s would pass
`capture()`. Keeping the retained quote in `displayQuote`, which no execution path reads, preserves
the invariant that only a fresh live WebSocket price authorizes an order.

The equity series also reads `livePrice` only, so a stale display quote can never seed the daily
series start point.

## UI

One mapping in `ui/portfolio/ValuationText.kt` is the only place that turns a valuation into text:

- `Live`, `Stale`, `CashOnly` → amount;
- `Unavailable` → `—`;
- `Stale` → caption with the quote's receipt time; `CashOnly`/`Live` → none.

The Portfolio headline, banner, and `TotalEquityCard` receive the same `Valuation`; the card appends
a live chart point only for `Live`. No composable falls back to `wallet.totalUsd`.

## Rejected alternatives

- **UI fallback to `wallet.totalUsd`**: understates a BTC position and lets each screen answer
  differently.
- **Non-null total with a cash default in the domain**: hides the same error one layer deeper.
- **Retain `latestPrice` for display**: would expose the retained quote to `ExecutionEligibility`.
- **Persist the last quote in this change**: a schema change for a display-only value; revisit only
  if cold-start continuity becomes a product requirement.
