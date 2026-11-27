# Design: Portfolio Total Equity YTD Chart

## Source of truth

- `trade` (existing) plus `cash_flow` (`DEPOSIT`, `WITHDRAWAL`, `SERIES_START`).
- The wallet remains a materialized balance. `usd_balance` and `btc_balance` are available balances; `reserved_usd`, `reserved_btc`, and `reserved_cost_basis` hold open limit-order reservations. Equity uses `usd_balance + reserved_usd` and `btc_balance + reserved_btc`.
- `SqlDelightWalletStore.initialize` writes `SERIES_START` once with the current totals. The replay ignores events before that row, which also makes upgrades from the old snapshot schema safe.

## Daily points

- `equity_point(at_epoch_ms, total_equity, usd_total, btc_total, mark_price)`.
- Build from the series start to yesterday's UTC close, using the 1d candle close. Today is the live point and is not persisted.
- Rebuild on start/foreground and when the UTC day changes. Missing days are backfilled on the next run with candle data.
- Rebuilding is idempotent (`INSERT OR REPLACE`); the legacy `equity_snapshot` table is dropped in migration `3.sqm`.

## Chart

- `EquitySeries` (persisted points) plus `LiveEquityPoint`, sampled at most once every five seconds.
- `CartesianChartHost(animationSpec = null, initialAnimationSpec = null)`: a newly appended x is never animated from zero.
- The y-range is padded by 5% of the data span, with a minimum span of 1% of the account value so tiny live moves do not fill the chart.
- The headline stays live; the chart only rebuilds when the sampled data changes.

## Semantics

- The chart is account value. Deposits and withdrawals move the line; no time-weighted return or percentage toggle is shown.
