# Portfolio Specification

## ADDED Requirements

### Requirement: Simulated top-ups and withdrawals

The system SHALL provide simulated USD top-ups and withdrawals that mutate only the local USD balance and append one `cash_flow` row in the same transaction. Each SHALL require a positive amount of at most two decimals, and a withdrawal SHALL not exceed the available USD balance. Each request SHALL carry an idempotency key, and replaying a key SHALL return the wallet without a second mutation. No request SHALL contact a payment rail, exchange, or credential.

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
