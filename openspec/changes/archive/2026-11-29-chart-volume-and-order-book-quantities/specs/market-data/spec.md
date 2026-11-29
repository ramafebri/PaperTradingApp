# Market Data Specification

## ADDED Requirements

### Requirement: Order-book level quantities

The order book SHALL display the resting quantity of each level in BTC next to its USD price on both sides, on the Market and Trade screens, with up to eight decimals and trailing zeros trimmed. A side shorter than the requested depth SHALL pad with empty rows rather than shifting the layout.

#### Scenario: Satoshi-level quantity

- **WHEN** a level holds `0.00000001` BTC
- **THEN** it renders as `0.00000001` and is not truncated to `0.00001`

#### Scenario: Short side

- **GIVEN** a side with fewer levels than the requested depth
- **WHEN** the book is drawn
- **THEN** the missing rows stay blank and the layout does not shift
