# Paper Trading Specification

## ADDED Requirements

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
