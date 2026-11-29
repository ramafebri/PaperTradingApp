# portfolio Specification

## Purpose

How the wallet's balances, reservations, cost basis, valuation, PnL, cash flows, and equity history are derived, persisted, and displayed.

## Requirements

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

### Requirement: Portfolio valuation status

The system SHALL expose exactly one derived valuation per state: live, stale, cash-only, or
unavailable. Live and stale values SHALL be total USD plus total BTC times the quote, in exact
decimal arithmetic, including amounts reserved by open limit orders. An unavailable valuation
SHALL display no numeric value.

#### Scenario: Reserved balances

- **GIVEN** a wallet with amounts reserved by open limit orders
- **WHEN** a valuation is derived
- **THEN** total USD and total BTC SHALL include the reserved amounts
- **AND** placing a limit order SHALL NOT change the valuation

#### Scenario: No quote observed

- **GIVEN** a wallet holding BTC and no quote observed since the process started
- **WHEN** the Portfolio screen renders
- **THEN** the valuation SHALL be unavailable
- **AND** no numeric total SHALL be displayed

### Requirement: Cash-only and stale valuation rules

A cash-only wallet (zero total BTC) SHALL equal its total USD balance without a quote and SHALL
report zero unrealized PnL. A stale valuation SHALL carry the quote's receipt time and SHALL be
presented with an as-of label. A stale or unavailable valuation SHALL keep trading disabled. A
cash-only valuation SHALL NOT disable trading while a live price is available.

#### Scenario: Offline with no BTC

- **GIVEN** a wallet whose total BTC is zero
- **WHEN** no quote is available
- **THEN** the valuation SHALL equal the total USD balance
- **AND** no stale or unavailable banner SHALL be shown

#### Scenario: Stale quote never authorizes

- **GIVEN** a wallet holding BTC and a previously observed quote
- **WHEN** the live feed disconnects
- **THEN** the valuation SHALL remain at the last quote's value, marked stale with its receipt time
- **AND** trading SHALL be disabled
- **AND** no order SHALL be authorized by the stale quote

#### Scenario: Cash-only valuation

- **GIVEN** a wallet whose total BTC is zero
- **WHEN** a live price is available
- **THEN** the valuation SHALL be cash-only
- **AND** trading SHALL remain enabled

#### Scenario: First tick after reconnect

- **GIVEN** a stale valuation from a disconnected session
- **WHEN** the first fresh tick of the new session arrives
- **THEN** the valuation SHALL become live on that update
- **AND** it SHALL NOT pass through an intermediate stale result

### Requirement: One valuation across the Portfolio screen

The Portfolio headline, status banner, unrealized PnL, and equity-card current value SHALL read the
same derived valuation. No screen-defined fallback to the USD balance is permitted.

#### Scenario: Headline and equity card agree

- **GIVEN** any valuation state
- **WHEN** the Portfolio screen renders
- **THEN** the headline and the equity card SHALL show the same value or the same absence of one

### Requirement: Unrealized PnL percentage

The derived valuation SHALL carry an unrealized PnL percentage equal to `unrealizedPnl / totalCostBasis × 100` in exact decimal arithmetic, in percent units, where `totalCostBasis` and `totalBtc` include amounts reserved by open limit orders. It SHALL be `null` when breakeven is undefined: no position, no quote, or non-positive cost basis.

#### Scenario: Equivalent to the breakeven form

- **GIVEN** a position with breakeven `totalCostBasis / totalBtc` and a current price
- **THEN** the percentage equals `(price - breakeven) / breakeven × 100`

#### Scenario: Open position with a gain

- **GIVEN** a wallet holding BTC with a positive unrealized PnL
- **WHEN** the Portfolio screen renders
- **THEN** the Unrealized PnL row SHALL show the dollar amount
- **AND** the percentage SHALL render directly beneath the amount, right-aligned
- **AND** both SHALL use the same gain/loss colour

#### Scenario: Open position with a loss

- **GIVEN** a wallet whose unrealized PnL is negative
- **THEN** the percentage SHALL be negative and SHALL be rendered in the loss colour

#### Scenario: Cash-only wallet

- **GIVEN** a wallet whose total BTC is zero
- **THEN** the unrealized amount SHALL be `$0.00`
- **AND** no percentage SHALL be shown, because breakeven is undefined

#### Scenario: Unavailable valuation

- **GIVEN** a wallet holding BTC and no observed quote
- **THEN** the unrealized amount SHALL read `Unavailable`
- **AND** the percentage SHALL read `—`
- **AND** neither SHALL authorize an order

#### Scenario: Stale valuation

- **GIVEN** a quote retained after the live feed disconnected
- **THEN** the percentage SHALL be derived from that same quote as the amount
- **AND** trading SHALL remain disabled while the valuation is stale

#### Scenario: Reserved BTC

- **GIVEN** BTC reserved by an open sell limit order
- **THEN** the percentage SHALL include that BTC and its reserved cost basis

### Requirement: Percentage derivation and eligibility

The percentage SHALL be derived in the same call as the unrealized amount and SHALL be unrounded until display. It SHALL NOT influence order eligibility.

#### Scenario: Derived with the amount

- **WHEN** the valuation is derived
- **THEN** the amount and percentage come from the same call
- **AND** the stored percentage keeps full precision

#### Scenario: Eligibility unchanged

- **WHEN** an order's eligibility is evaluated
- **THEN** the percentage does not participate in the decision

### Requirement: Percentage display formatting

A percentage SHALL be rendered with two decimals, a trailing `%`, and a leading `+` only when the
value is positive after rounding. A value that rounds to zero SHALL render as `0.00%`. Rounding
SHALL affect the displayed copy only; the derived percentage SHALL NOT be stored rounded.

#### Scenario: Small positive percentage

- **GIVEN** a derived percentage of `0.001`
- **THEN** the display SHALL read `0.00%`, not `+0.00%`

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

### Requirement: Simulated top-ups and withdrawals

The system SHALL provide simulated USD top-ups and withdrawals that mutate only the local USD balance and append one `cash_flow` row in the same transaction. Each SHALL require a positive amount of at most two decimals, and a withdrawal SHALL not exceed the available USD balance. Each SHALL carry an idempotency key whose replay returns the wallet without a second mutation. No request SHALL contact a payment rail or exchange.

#### Scenario: Top-up

- **GIVEN** a wallet with a USD balance
- **WHEN** the user confirms a valid top-up amount
- **THEN** the available USD balance increases by exactly that amount
- **AND** one `DEPOSIT` cash-flow row is committed in the same transaction
- **AND** the amount field clears

#### Scenario: Withdrawal beyond available balance

- **GIVEN** a withdrawal amount greater than the available USD balance
- **WHEN** the user attempts to confirm it
- **THEN** the confirm action is disabled and no wallet mutation occurs

#### Scenario: Replayed cash flow

- **GIVEN** a cash-flow row already exists for an idempotency key
- **WHEN** the same request is applied again
- **THEN** the wallet is returned unchanged
- **AND** no second cash-flow row is written

### Requirement: Year-to-date trade statistics

The system SHALL derive year-to-date order count, traded volume in USD, closed trades, wins, losses, and win rate from the trade ledger since 1 January 00:00 in the device time zone. Win rate SHALL be null when no trade has closed, and every monetary value SHALL use exact decimal arithmetic.

#### Scenario: Trades this year

- **WHEN** the ledger holds trades recorded since the year start
- **THEN** order count and traded volume include only those trades
- **AND** wins and losses count only closed trades

#### Scenario: No closed trades

- **GIVEN** no trade has been closed this year
- **THEN** the win rate is shown as a dash instead of a number
