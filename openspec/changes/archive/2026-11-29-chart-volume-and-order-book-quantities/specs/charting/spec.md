# Charting Specification

## ADDED Requirements

### Requirement: Candle volume pane

The Market screen SHALL draw one volume bar per candle in a pane directly below the price pane and above the date axis, sized by the candle's base-asset volume. A bar SHALL be green for an up candle, red for a down candle, and neutral for a doji. Volume SHALL be display-only and SHALL NOT affect execution.

#### Scenario: Bars follow their candles

- **WHEN** the chart is drawn at any scroll position
- **THEN** each bar uses its candle's colour and sits under its candle body

#### Scenario: Empty or zero volume

- **GIVEN** an empty candle list, an all-zero volume series, or a zero-volume current candle
- **WHEN** the chart is drawn
- **THEN** no pane crashes and no axis degenerates
