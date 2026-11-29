# paper-trading Specification

## Purpose

The local paper-trading engine: wallet initialization, market and limit order entry, reservation accounting, exact local execution, cancellation and modification, the append-only ledger, and background limit matching.

## Requirements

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

#### Scenario: Order submission

- **WHEN** the user submits a valid amount
- **THEN** the order is sent directly from the ticket with no separate review step
- **AND** no balance changes before the commit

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

#### Scenario: Price changes before submission

- **GIVEN** the displayed price changes before the user submits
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

- **GIVEN** a submission created one `local_order_id` that is retained in saved UI state across recreation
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

### Requirement: Background limit-order matching

The system SHALL match resting limit orders against every fresh aggregate-trade tick, including while the app is not foregrounded, and SHALL NOT require a kline snapshot to do so. A tick SHALL remain eligible only while its monotonic age is within the existing 10-second freshness threshold. Price display state SHALL remain derived from the foreground kline stream, so a background tick never authorizes a manual order.

#### Scenario: Limit crosses while backgrounded

- **GIVEN** a resting BUY limit order and the app has been backgrounded (no kline snapshot)
- **WHEN** a fresh aggregate-trade tick at or below the limit price arrives
- **THEN** the order is settled at its limit price in one wallet-and-ledger transaction
- **AND** the order becomes FILLED and the fill appears in the ledger

#### Scenario: Stale background tick

- **GIVEN** a resting limit order and the app is backgrounded
- **WHEN** an aggregate-trade tick older than the freshness threshold is evaluated
- **THEN** no order is filled

#### Scenario: Process death restart

- **GIVEN** the OS restarted the foreground service after process death with no UI
- **WHEN** the service starts the session store and a crossing tick arrives
- **THEN** the restored open order can still fill

### Requirement: Fill notification while the app is not visible

The system SHALL post a notification for each committed limit-order fill while the app is not visible. The notification SHALL be posted only after the wallet and ledger transaction commits, SHALL identify the side, BTC quantity, execution price, and USD amount, and SHALL open the app when tapped. No fill notification SHALL be posted while the app is visible.

#### Scenario: Fill in the background

- **WHEN** a limit order fills while the app is backgrounded and notifications are permitted
- **THEN** one notification is posted for that fill
- **AND** tapping it opens the app

#### Scenario: Fill while visible

- **WHEN** a limit order fills while the app is foregrounded
- **THEN** the in-app fill feedback is shown and no notification is posted

### Requirement: Background streaming lifecycle (Android)

The Android foreground service SHALL show an ongoing, non-dismissible notification with a Stop action while it streams. A user stop SHALL last only until the app is next opened; opening the app SHALL restart the service. The service SHALL start the session store so it can stream without the UI, and SHALL stop cleanly when the platform's dataSync foreground-service timeout expires.

#### Scenario: Reopen after stop

- **GIVEN** the user stopped background streaming from the notification
- **WHEN** the user opens the app
- **THEN** the foreground service starts again and the ongoing notification returns

#### Scenario: Foreground-service timeout

- **WHEN** the platform times out the dataSync foreground service
- **THEN** the service stops without crashing
- **AND** opening the app restores streaming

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
