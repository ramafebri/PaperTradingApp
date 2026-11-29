# Charting Specification

## ADDED Requirements

### Requirement: Visible-range price axis

The candle and equity charts SHALL derive the value axis from the visible range in exact-decimal arithmetic: a span floored at 0.01% of the value and at 0.01, padded by 4% on each side, then widened outward to the nearest whole step. The step SHALL be the smallest value in `1`, `2`, `2.5`, `5` times a power of ten that is at least the padded span divided by six, and labels SHALL use the smallest precision that prints the step exactly.

#### Scenario: Short intraday span

- **GIVEN** a 1m window whose visible span is tens of USD at a BTC price near 59,500
- **WHEN** the axis is fitted
- **THEN** it places three to eight labels within the span
- **AND** no label sits on the plot edge

#### Scenario: Flat window

- **GIVEN** a window whose high equals its low
- **WHEN** the axis is fitted
- **THEN** the span is floored so the axis still draws ticks

#### Scenario: Equity floor

- **GIVEN** an equity series whose values approach zero
- **WHEN** the equity axis is fitted
- **THEN** no tick is placed below zero
