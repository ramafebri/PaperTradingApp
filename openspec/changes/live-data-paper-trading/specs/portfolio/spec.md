# Portfolio Specification

## ADDED Requirements

### Requirement: Persistent dual-wallet balances

The system SHALL persist exact USD and BTC balances locally and restore them after process restart without requiring market connectivity.

#### Scenario: Offline restart

- **GIVEN** committed trades exist and the device is offline
- **WHEN** the app restarts
- **THEN** the restored USD/BTC balances, ledger, remaining cost basis, and cumulative realized PnL exactly match their last committed state

### Requirement: Dynamic portfolio valuation

The system SHALL calculate total portfolio value as `USD balance + BTC balance × active BTC/USD price` and update it when a valid live price arrives.

#### Scenario: Price update

- **GIVEN** a restored wallet and valid active price
- **WHEN** a new valid WebSocket tick arrives
- **THEN** total portfolio value recalculates from the unchanged local balances and new price

#### Scenario: Offline or stale valuation

- **WHEN** only a stale price or no price is available
- **THEN** the valuation is marked stale or unavailable
- **AND** the app does not represent it as live

### Requirement: Average-cost position accounting

The system SHALL track remaining cost basis, average entry price, cumulative realized PnL, and unrealized PnL using average-cost accounting. Every accounting division SHALL use 34 significant digits with `TOWARDS_ZERO` rounding. Cost-basis relief SHALL be calculated directly from pre-sale balances, never through a rounded average-entry intermediate.

#### Scenario: First and subsequent buys

- **WHEN** a buy commits
- **THEN** its USD amount is added to remaining cost basis
- **AND** average entry price is `divide34TowardsZero(remaining cost basis, remaining BTC quantity)` when the quantity is positive

#### Scenario: Profitable or losing sell

- **GIVEN** pre-sale BTC balance `B`, remaining cost basis `C`, sold quantity `Q`, and sell proceeds `A`
- **AND** `R = truncate34((C × Q) / B)`
- **WHEN** the sell commits
- **THEN** realized PnL increases by `A − R`
- **AND** remaining cost basis decreases by `R`
- **AND** no new acquisition price is introduced for the remaining position

#### Scenario: Average entry after partial sell

- **GIVEN** a partial sell used the direct cost-basis allocation formula
- **WHEN** average entry is derived again
- **THEN** it remains conceptually unchanged apart from the specified decimal representation rounding
- **AND** exact test expectations follow the division and allocation formulas rather than bit-for-bit equality

#### Scenario: Position fully closed

- **WHEN** the BTC balance reaches exactly zero after a sell
- **THEN** average entry price and remaining cost basis are zero
- **AND** cumulative realized PnL is retained

#### Scenario: Residual position after Max sell

- **WHEN** a Max sell leaves a positive residual BTC balance
- **THEN** the remaining cost basis is reduced only by the specified prorata allocation
- **AND** average entry and unrealized PnL continue to be derived for that residual position

#### Scenario: Open position valuation

- **GIVEN** remaining BTC quantity `B`, remaining cost basis `C`, and usable price `P`
- **WHEN** portfolio metrics are displayed
- **THEN** unrealized PnL is `B × P − C`
- **AND** this is mathematically equivalent to `B × (P − average entry)` without propagating average-entry display rounding

#### Scenario: No open position

- **WHEN** BTC balance is zero
- **THEN** average entry price and unrealized PnL display as zero or not applicable, consistently
- **AND** realized PnL remains visible

### Requirement: Durable and recoverable local state

The system SHALL store wallet balances, remaining cost basis, cumulative realized PnL, the trade ledger, and chart cache in an on-device database and SHALL preserve them across compatible app upgrades.

#### Scenario: Atomic trade recovery

- **GIVEN** a trade commit is interrupted or fails
- **WHEN** local state is reopened
- **THEN** it contains the wallet mutation, updated cost basis and realized PnL, and the ledger entry together, or none of them

#### Scenario: Schema upgrade

- **WHEN** a database schema migration is required
- **THEN** existing balances, trade history, remaining cost basis, and cumulative realized PnL are preserved
