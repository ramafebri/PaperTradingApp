# Market Data Specification

## ADDED Requirements

### Requirement: 24-hour high, low, and volume statistics

The Market header SHALL display the 24-hour high, 24-hour low, base-asset volume in BTC, and quote volume in USD from the existing ticker response, with compact USD notation for large volumes. The figures SHALL show a placeholder until the first response, keep the last values greyed on a failed refresh, and SHALL NOT change execution eligibility.

#### Scenario: Values present

- **WHEN** a ticker response has been received
- **THEN** the four figures render beside the price with grouped USD prices and a labelled BTC volume
- **AND** the quote volume never shows `USDT`

#### Scenario: Pending first response

- **WHEN** no ticker response has arrived
- **THEN** the figures show a placeholder

#### Scenario: Failed refresh

- **WHEN** a refresh fails
- **THEN** the last figures stay visible and greyed
- **AND** trading eligibility is unchanged
