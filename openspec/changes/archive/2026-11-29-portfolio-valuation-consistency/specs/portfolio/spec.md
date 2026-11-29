# Portfolio Specification

## ADDED Requirements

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
