# Proposal: Portfolio Total Equity YTD Chart

## Why

The Portfolio screen shows only the current total value and point-in-time metrics. Users cannot see how their equity evolved, which is the most natural way to judge trading performance. No equity history is persisted today, so the curve cannot be reconstructed reliably (top-ups and withdrawals are not logged).

## What Changes

- Persist timestamped total-equity snapshots (`USD balance + BTC balance × price`, the existing `PortfolioAccounting.value` formula) in a new SQLDelight `equity_snapshot` table, delivered through schema migration v1 → v2.
- Record snapshots at three moments: the first live price of a session, at most once per hour while the app is foregrounded with a live price, and immediately after each successful trade, top-up, or withdrawal. Snapshot writes are best-effort and never fail a wallet mutation.
- Expose the year-to-date snapshot history through `AppUiState.equityHistory`, loaded at session start with a local-timezone Jan 1 cutoff and appended as new snapshots are recorded.
- Render a "Total Equity" card on the Android Portfolio screen: a YTD PnL headline (current total value minus the first YTD snapshot, colored by sign) above a Vico line chart of the YTD equity history, with date labels on the bottom axis and compact USD labels (`K`/`M`) on the end axis. Scroll, zoom, and range selection are not included; the window is fixed to year-to-date.
- An empty state explains that history accumulates as snapshots are recorded.

## Out of Scope

- Time ranges other than YTD (1W/1M/3M/1Y/All) and range-selector UI.
- Backfilling or reconstructing equity history before the feature ships; the curve starts accumulating from first launch after upgrade.
- A SwiftUI equity chart on iOS (the shared state field is available for a future screen).
- Snapshot pruning, retention policies, or export.
- Marking the chart with individual trade/top-up events.

## Success Criteria

- An upgraded install migrates cleanly: existing wallet, trades, and candles are intact and the new table exists.
- A fresh install records its first snapshot once a live price arrives, and the Portfolio screen shows an empty state until at least two points exist.
- A committed trade, top-up, or withdrawal immediately adds a snapshot visible on the chart without restarting.
- Snapshots survive process restart, and the YTD curve and PnL headline match the recorded history.
- A failed snapshot write never blocks or rolls back a trade, top-up, or withdrawal.
- No buy, sell, top-up, or withdraw action sends a trading network request as a result of this change.
