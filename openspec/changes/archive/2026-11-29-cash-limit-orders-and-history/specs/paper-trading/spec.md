# Paper Trading Specification

## ADDED Requirements

### Requirement: Limit order entry and reservation

The system SHALL accept BUY and SELL limit orders with a positive USD limit price and a positive BTC quantity. A limit BUY SHALL reserve USD equal to price times quantity from the available balance; a limit SELL SHALL reserve the BTC quantity and its prorata share of remaining cost basis. Reserving SHALL NOT change total balances, total cost basis, or realized PnL. An order SHALL be rejected when the price or quantity is not positive or the available balance is insufficient.

#### Scenario: Buy reservation

- **GIVEN** available USD and a positive limit price and quantity
- **WHEN** a limit BUY is placed
- **THEN** available USD decreases by exactly price times quantity
- **AND** reserved USD increases by the same amount
- **AND** total USD is unchanged

#### Scenario: Sell reservation

- **GIVEN** available BTC with remaining cost basis
- **WHEN** a limit SELL is placed
- **THEN** the BTC quantity in the wallet plus its prorata cost basis moves from available to reserved
- **AND** total BTC and total cost basis are unchanged
- **AND** realized PnL is unchanged

#### Scenario: Insufficient funds

- **GIVEN** a limit BUY whose cost exceeds available USD, or a limit SELL whose quantity exceeds available BTC
- **WHEN** the order is placed
- **THEN** it is rejected and no order or reservation is persisted

### Requirement: Limit order cancellation and modification

The system SHALL release an order's reservation when it is cancelled or when all open orders are cancelled together. A modification SHALL cancel the resting order and place a replacement for the same side at the new price and quantity in one user action; if the replacement cannot be placed, the original reservation stays released and the error is surfaced. Cancelling or modifying an order that is no longer open SHALL leave the wallet unchanged.

#### Scenario: Cancel one order

- **WHEN** the user cancels an open order
- **THEN** its reserved USD or BTC and cost basis return to the available balance
- **AND** the order is no longer listed

#### Scenario: Cancel all

- **WHEN** the user cancels all open orders
- **THEN** every open order is closed and each reservation is released
- **AND** cancelling again releases nothing

#### Scenario: Modify an order

- **WHEN** the user confirms a modified price and quantity
- **THEN** the original order is cancelled and a replacement for the same side is placed
- **AND** the reservation matches the replacement's price and quantity
- **AND** a failed replacement reports an error instead of leaving a partial reservation
