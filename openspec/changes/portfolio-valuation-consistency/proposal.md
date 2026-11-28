# Proposal: Portfolio Valuation Consistency

## Why

The Portfolio screen shows `—` for the total value whenever the live feed is down, even though the
wallet balances are present, because `PortfolioAccounting.value` returns a null total without a
price. At the same moment the Total Equity card falls back to `wallet.totalUsd` inside the
composable, so the two numbers disagree on one screen. The same fallback will be answered
differently again by any future iOS portfolio screen.

Three structural causes sit behind this:

- Derived valuation is stored in `AppUiState` and recomputed at five call sites, each passing its own
  price. `portfolio()` also reads `mutableState.value.priceAvailability` while inside an update, so
  the first live tick after a reconnect is classified stale for one state emission.
- Three states (live, stale, unavailable) are encoded as a nullable amount plus two booleans, one of
  which (`priceStale`) also means "no price at all".
- A wallet holding only cash still needs a price to show its value, although that value is exactly
  its USD balance.

## What Changes

- Replace `Portfolio.totalValue`/`unrealizedPnl`/`priceAvailable`/`priceStale` with one sealed
  `Valuation`: `Live`, `Stale(asOf)`, `CashOnly`, `Unavailable`.
- A wallet with zero BTC values exactly at its total USD balance without any quote; a stale quote is
  shown with an as-of label instead of a dash; an unavailable valuation shows no number.
- Split the price state into `livePrice` (live only; execution, market/trade screens, equity series)
  and `displayQuote` (last observed price for valuation display). `priceAvailability` becomes a
  computed property of those two.
- Derive the portfolio in exactly one reducer applied by every session mutation.
- Route the Portfolio headline, banner, unrealized PnL, and equity-card current value through one
  status mapping, with no screen-level fallback to the USD balance.
- Record the valuation rules in OpenSpec and `AGENTS.md`.

## Out of Scope

- Persisting the last quote or valuation across process restarts; a cold start with BTC and no quote
  remains unavailable.
- Estimating offline value from the last daily candle close.
- Any change to execution authorization, freshness thresholds, or order rules. A retained display
  quote is never visible to `ExecutionEligibility`.
- An iOS portfolio screen (the shared state stays consumable; only a rename touches Swift).
- Archiving this change.

## Success Criteria

- Offline with a BTC position: last known value shown with an as-of label, trading disabled.
- Offline with zero BTC: exact USD total, no banner.
- Cold start offline with BTC: no numeric valuation, no stale claim.
- Portfolio headline and Total Equity card always show the same valuation state and number.
- The first tick after a reconnect is live on that update; no stale flash.
- No valuation consumer reads the retained quote for execution, and no order request is sent by
  buy, sell, top-up, or withdraw.
- A stale or unavailable valuation never makes `canSubmitOrder` true.
