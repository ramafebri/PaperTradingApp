# Portfolio Specification

## ADDED Requirements

### Requirement: Unrealized PnL percentage

The derived valuation SHALL carry an unrealized PnL percentage equal to
`unrealizedPnl / totalCostBasis × 100` in exact decimal arithmetic, in percent units, where
`totalCostBasis` and `totalBtc` include amounts reserved by open limit orders. This is the same
quantity as `(price - breakeven) / breakeven`, with `breakeven = totalCostBasis / totalBtc`.

The percentage SHALL be derived in the same call as the unrealized amount, SHALL be unrounded until
display, and SHALL NOT influence order eligibility. It SHALL be `null` when breakeven is undefined:
no position, no quote, or non-positive cost basis.

#### Scenario: Open position with a gain

- **GIVEN** a wallet holding BTC with a positive unrealized PnL
- **WHEN** the Portfolio screen renders
- **THEN** the Unrealized PnL row SHALL show the dollar amount
- **AND** the percentage SHALL render directly beneath the amount, right-aligned
- **AND** both SHALL use the same gain/loss colour

#### Scenario: Open position with a loss

- **GIVEN** a wallet whose unrealized PnL is negative
- **THEN** the percentage SHALL be negative and SHALL be rendered in the loss colour

#### Scenario: Cash-only wallet

- **GIVEN** a wallet whose total BTC is zero
- **THEN** the unrealized amount SHALL be `$0.00`
- **AND** no percentage SHALL be shown, because breakeven is undefined

#### Scenario: Unavailable valuation

- **GIVEN** a wallet holding BTC and no observed quote
- **THEN** the unrealized amount SHALL read `Unavailable`
- **AND** the percentage SHALL read `—`
- **AND** neither SHALL authorize an order

#### Scenario: Stale valuation

- **GIVEN** a quote retained after the live feed disconnected
- **THEN** the percentage SHALL be derived from that same quote as the amount
- **AND** trading SHALL remain disabled while the valuation is stale

#### Scenario: Reserved BTC

- **GIVEN** BTC reserved by an open sell limit order
- **THEN** the percentage SHALL include that BTC and its reserved cost basis

### Requirement: Percentage display formatting

A percentage SHALL be rendered with two decimals, a trailing `%`, and a leading `+` only when the
value is positive after rounding. A value that rounds to zero SHALL render as `0.00%`. Rounding
SHALL affect the displayed copy only; the derived percentage SHALL NOT be stored rounded.

#### Scenario: Small positive percentage

- **GIVEN** a derived percentage of `0.001`
- **THEN** the display SHALL read `0.00%`, not `+0.00%`
