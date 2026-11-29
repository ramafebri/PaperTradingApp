# Implementation Tasks

Each task is scoped to at most two hours. Logic tasks include focused tests using the existing kotlin.test/fake conventions. The UI is verified manually with deterministic state; this change adds no automated UI-test suite.

## 1. Schema and persistence

- [x] 1.1 Generate the baseline schema file (`1.db`) before modifying `.sq` files so migration verification has a baseline.
- [x] 1.2 Add `EquitySnapshot.sq` with the `equity_snapshot` table (autoincrement id, `recorded_at_epoch_ms`, `total_equity` TEXT via Decimal adapter) plus `insertSnapshot` and `selectSince` ascending queries.
- [x] 1.3 Add migration `1.sqm` with the CREATE TABLE statement; regenerate schema (`2.db`) and verify the v1 → v2 migration passes.
- [x] 1.4 Register `equity_snapshotAdapter` in `createDatabase`; verify generated-database compilation.

## 2. Domain and persistence

- [x] 2.1 Add `EquitySnapshot(recordedAt, totalEquity)` and `yearToDateStart(now, timeZone)` to `domain/model`; test Dec 31 23:59 vs Jan 1 00:00 local boundaries.
- [x] 2.2 Add `EquitySnapshotStore` port (`record`, `history(since)`) and implement `SqlDelightEquitySnapshotStore` following `SqlDelightWalletStore` idioms.

## 3. Session recording

- [x] 3.1 Add `equityHistory` to `AppUiState` and load the YTD history at session start; test the cutoff filtering with a fake store.
- [x] 3.2 Add the foreground-coupled hourly equity job with a monotonic guard, recording on first live price; test first-record and guard suppression.
- [x] 3.3 Record snapshots after successful trade (execution price), top-up, and withdraw (latest price), skipping when wallet or price is absent; test each path including the skip.
- [x] 3.4 Wrap all snapshot writes in `runCatching`; test that a failing snapshot store does not fail a trade.

## 4. Android UI

- [x] 4.1 Implement `TotalEquityCard` in `ui/portfolio/EquityChart.kt`: title, signed YTD PnL headline, Vico line chart (static, YTD window, `d MMM` bottom labels, compact USD end labels), empty state under two points.
- [x] 4.2 Insert the card into `PortfolioScreen` after the total-value headline and make the root column vertically scrollable.

## 5. Wiring and verification

- [x] 5.1 Register `SqlDelightEquitySnapshotStore` in Android Koin and the iOS session factory; verify both store constructors receive it.
- [x] 5.2 Run `./gradlew :sharedLogic:build` and `./gradlew :app:assembleDebug`; run `openspec validate add-portfolio-equity-chart --strict`.
- [ ] 5.3 Manual Android pass: fresh install (empty state → first point → trade/top-up adds points → restart persists) and upgrade install (migration preserves wallet/trades).
- [x] 5.4 Verify no buy, sell, top-up, or withdraw action sends a trading network request.
