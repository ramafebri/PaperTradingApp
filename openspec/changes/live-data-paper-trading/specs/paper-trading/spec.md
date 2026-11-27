# Paper Trading Specification

## ADDED Requirements

### Requirement: Local wallet initialization

The system SHALL create exactly one local wallet with 10,000 USD and 0 BTC when no wallet exists and SHALL launch without authentication.

#### Scenario: First launch

- **WHEN** a new installation opens
- **THEN** the wallet contains exactly 10,000 USD and 0 BTC
- **AND** no login or registration is requested

#### Scenario: Existing wallet launch

- **WHEN** an installation with a persisted wallet opens
- **THEN** existing balances and accounting history are restored
- **AND** initialization does not reset or overwrite them

### Requirement: USD-denominated market order entry

The system SHALL support market Buy and Sell orders entered as a positive USD amount with at most 2 decimal places, zero fees, and zero slippage. Preset amounts (25%, 50%, Max) SHALL be floored to whole cents so a preset never exceeds the available balance. Max sell SHALL use the largest whole-cent USD amount not exceeding the BTC balance's live USD value with the normal quantity formula, so it may leave residual BTC dust without guaranteeing full liquidation.

#### Scenario: Buy amount and presets

- **WHEN** the user enters a buy amount or selects a preset
- **THEN** the amount represents USD to debit
- **AND** 25%, 50%, and Max use that fraction of available USD

#### Scenario: Sell amount and presets

- **WHEN** the user enters a sell amount or selects a preset
- **THEN** the amount represents the live USD value of BTC to sell
- **AND** 25%, 50%, and Max use that fraction of the BTC balance's current live USD value

#### Scenario: Max sell leaves dust

- **GIVEN** flooring the BTC balance's live USD value to cents produces an amount smaller than the exact product
- **WHEN** the Max sell is executed
- **THEN** exactly the floored USD amount is credited
- **AND** quantity is calculated by the normal truncated `A / P` rule
- **AND** any residual BTC remains in the wallet without a forced cost-basis reset

#### Scenario: Order review

- **WHEN** the user proceeds with a valid amount
- **THEN** the app displays side, USD amount, estimated BTC quantity, and estimated execution price for confirmation
- **AND** the quote is identified as indicative
- **AND** no balance changes before confirmation

### Requirement: Exact local execution

The system SHALL execute a confirmed order entirely locally using the exact eligible WebSocket price atomically captured by the serialized executor at execution start. The immutable snapshot SHALL determine the fill without changing if another tick arrives during the database transaction. The system SHALL NOT send an order, account, or wallet mutation request to Binance or any other server.

#### Scenario: Successful buy

- **GIVEN** a fresh eligible price `P`, valid USD amount `A`, and sufficient USD
- **WHEN** the buy is confirmed
- **THEN** BTC quantity `Q = truncate34(A / P)` is credited
- **AND** exactly `A` USD is debited
- **AND** one trade ledger entry is committed atomically

#### Scenario: Successful sell

- **GIVEN** a fresh eligible price `P`, valid USD amount `A`, and sufficient BTC
- **WHEN** the sell is confirmed
- **THEN** BTC quantity `Q = truncate34(A / P)` is debited
- **AND** exactly `A` USD is credited
- **AND** one trade ledger entry is committed atomically

#### Scenario: Price changes during review

- **GIVEN** the displayed price changes before confirmation
- **WHEN** the order is submitted
- **THEN** the executor captures the latest accepted eligible WebSocket price at execution start
- **AND** verifies that it belongs to the current foreground session, is still latest, and satisfies monotonic freshness
- **AND** recalculates quantity and revalidates available balances before committing

#### Scenario: Price changes after execution capture

- **GIVEN** the executor has captured an immutable eligible price snapshot
- **WHEN** a newer tick arrives while the trade transaction is running
- **THEN** the in-flight fill continues to use the captured snapshot
- **AND** the UI displays the actual committed fill afterward

#### Scenario: Stale price at submission

- **GIVEN** an order was prepared while a price was live
- **WHEN** the price is stale, disconnected, backgrounded, superseded, or from an obsolete session at execution capture
- **THEN** the order is rejected without changing balances or appending a ledger entry
- **AND** the user is informed that live pricing is required

### Requirement: Balance and input safety

The system SHALL use exact decimal arithmetic for order and wallet calculations and SHALL reject invalid or unaffordable orders without partial mutation. Every domain division SHALL use 34 significant digits with `TOWARDS_ZERO` rounding; display rounding SHALL remain separate from stored values.

#### Scenario: Invalid amount

- **WHEN** an amount is zero, negative, non-numeric, non-finite, carries more than 2 decimal places, or otherwise cannot produce a positive valid BTC quantity
- **THEN** execution is unavailable or rejected with a useful validation message

#### Scenario: Insufficient USD or BTC

- **WHEN** the calculated debit exceeds the corresponding available wallet balance
- **THEN** the order is rejected without changing either balance or the ledger

#### Scenario: Maximum balance order

- **WHEN** Max is selected
- **THEN** the order does not round the required debit above the available balance
- **AND** stored calculations are not determined by binary floating-point arithmetic
- **AND** any residual BTC dust after a Max sell remains valid persisted state

#### Scenario: Duplicate submission

- **GIVEN** a review created one `local_order_id` that is retained in saved UI state across recreation
- **WHEN** the user taps confirmation repeatedly or a submission is retried with that identifier
- **THEN** at most one fill and one ledger entry are created for that identifier
- **AND** retrying an already committed identifier returns the original fill without changing the wallet

#### Scenario: Persistence failure

- **WHEN** the wallet update or ledger insert cannot be committed
- **THEN** neither is persisted
- **AND** the UI does not report a successful trade

### Requirement: Chronological trade ledger

The system SHALL persist an append-only ledger containing every committed fill and display it newest-first in commit order defined by the auto-incrementing `ledger_id`, so ordering stays deterministic when fills share a timestamp or the device clock changes.

#### Scenario: Trade recorded

- **WHEN** a trade commits
- **THEN** its record includes `local_order_id`, Buy/Sell side, execution price, BTC quantity, USD amount, zero fee, execution/source timestamp, local receive timestamp, and local recorded timestamp
- **AND** it appears in the ledger after the successful commit

#### Scenario: Restart with trade history

- **WHEN** the app process is restarted
- **THEN** all committed trades are restored in deterministic chronological order
- **AND** no network response is required to read them
