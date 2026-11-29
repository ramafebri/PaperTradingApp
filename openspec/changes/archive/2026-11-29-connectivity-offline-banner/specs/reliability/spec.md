# Reliability Specification

## ADDED Requirements

### Requirement: Connectivity banner

The system SHALL observe device connectivity at the application level and SHALL show one red "No Internet Connection" banner above every screen while the device has no network. The banner SHALL appear without navigation, persist across screen changes, and disappear when connectivity returns. Connectivity SHALL remain distinct from the WebSocket session and price freshness, and the banner SHALL NOT by itself authorise execution.

#### Scenario: Airplane mode

- **WHEN** the device loses network connectivity on any screen
- **THEN** the banner appears above the current screen
- **AND** navigating to another screen keeps it visible

#### Scenario: Connectivity restored

- **WHEN** the device regains connectivity
- **THEN** the banner disappears

#### Scenario: Launch offline

- **GIVEN** the app starts with no network
- **THEN** the banner is visible from the first frame
- **AND** any cached chart, balances, and history remain readable
