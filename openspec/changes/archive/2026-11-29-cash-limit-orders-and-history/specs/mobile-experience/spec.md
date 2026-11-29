# Mobile Experience Specification

## ADDED Requirements

### Requirement: Cash management screens

The system SHALL present Top Up and Withdraw as full-screen forms reachable from the Portfolio screen. Each SHALL show the current available USD balance, a USD amount field, a confirmation action disabled until the amount is valid, and a close action that dismisses the form without changing the wallet.

#### Scenario: Open and close

- **WHEN** the user chooses Top Up or Withdraw on the Portfolio screen
- **THEN** the corresponding form replaces the screen content with the bottom navigation still visible
- **AND** closing it returns to the Portfolio screen and leaves the wallet unchanged

#### Scenario: Confirm action state

- **WHEN** the entered amount is empty, malformed, zero, or for a withdrawal above the available balance
- **THEN** the confirm action is disabled

### Requirement: History filtering and paging

The system SHALL page the append-only trade ledger by ledger id, newest first, and SHALL filter the displayed entries by side (All, Buy, Sell) without another database read. The screen SHALL name the active filter in its empty state and SHALL keep loaded entries visible when a page fails.

#### Scenario: Filter by side

- **WHEN** the user chooses All, Buy, or Sell
- **THEN** only matching loaded entries are shown
- **AND** the choice survives screen recreation

#### Scenario: Load an older page

- **WHEN** the list nears its end and an older page exists
- **THEN** the next page is appended without replacing the loaded entries
- **AND** no further page is requested when the ledger is exhausted

#### Scenario: Empty or failed page

- **WHEN** no entry matches the active filter
- **THEN** the empty state names that filter
- **WHEN** a page fails
- **THEN** the loaded entries stay visible with an error
