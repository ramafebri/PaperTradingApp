# Portfolio Specification

## ADDED Requirements

### Requirement: Append-only cash-flow ledger

The system SHALL persist deposits, withdrawals, and the equity-series start in an append-only `cash_flow` table (`DEPOSIT`, `WITHDRAWAL`, `SERIES_START`). Each row SHALL carry an idempotency key and SHALL be written in the same database transaction as the wallet mutation it describes. `SERIES_START` SHALL be written once and SHALL record the total USD and BTC balances at that moment.

#### Scenario: Idempotent cash movement

- **GIVEN** a cash-flow row with a given idempotency key exists
- **WHEN** the same top-up or withdrawal is applied again
- **THEN** the wallet SHALL NOT change again

### Requirement: Derived account-value series

The system SHALL derive account value from the ledger: replay trades and cash flows recorded after the latest `SERIES_START`, value each UTC day at its daily close, and persist one `equity_point` per day. Rebuilding SHALL be idempotent. When a daily candle is unavailable, that day SHALL be skipped; no stale price or cash-only valuation SHALL be substituted.

#### Scenario: Backfill after being offline

- **GIVEN** the app was not running for several days
- **WHEN** it starts and daily candles are available
- **THEN** the missing daily points are derived and persisted

### Requirement: Account-value chart

The chart SHALL display the persisted account-value points plus a live point sampled at most every five seconds. Deposits and withdrawals SHALL move the line (account-value semantics); no time-weighted return is shown. The chart model SHALL be rebuilt only when the sampled series changes, and difference animations SHALL be disabled.

#### Scenario: Live price ticks

- **GIVEN** a live price feed
- **WHEN** prices tick several times per second
- **THEN** the chart SHALL NOT rebuild or animate on each tick; only the five-second live point and the headline value update

#### Scenario: Missing live price

- **WHEN** no live price is available
- **THEN** the live point SHALL NOT be appended; only persisted daily points are shown

### Requirement: Limit-order reservations are neutral

Open limit orders SHALL reserve available balances without changing total balances. `USD balance` and `BTC balance` SHALL show available amounts; total equity SHALL include reserved amounts.

#### Scenario: Placing a limit order

- **GIVEN** a wallet with USD balance
- **WHEN** a limit buy order is placed
- **THEN** available USD SHALL decrease and total equity SHALL stay unchanged
