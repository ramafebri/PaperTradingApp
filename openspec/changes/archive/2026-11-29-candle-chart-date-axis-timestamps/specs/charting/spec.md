# Charting Specification

## ADDED Requirements

### Requirement: Candle chart date-axis ticks

The system SHALL place one date label every `stride` candles, where `stride` is the smallest whole count that keeps adjacent labels at least one maximum label width plus 16 px apart at the current x spacing. Each tick SHALL be a candle open time: an epoch multiple of the interval duration for `1m`, `15m`, `1h`, and `1d`; Monday 00:00 UTC for `1w`; or a month start at 00:00 UTC for `1M`. The date axis SHALL reserve no horizontal layer padding.

#### Scenario: Daily stride

- **GIVEN** 30 daily candles at about 33 px per candle and a 150 px label width
- **WHEN** the axis lays out ticks
- **THEN** the stride is 6 candles
- **AND** a daily label appears every 6 days

#### Scenario: Label timestamps

- **WHEN** the interval is `1d`, `1w`, or `1M`
- **THEN** labels read `yyyy-MM-dd HH:mm` in the device time zone
- **WHEN** the interval is `1m`, `15m`, or `1h`
- **THEN** labels read `HH:mm`

#### Scenario: No label fits whole

- **GIVEN** a window narrower than one stride
- **WHEN** the axis lays out ticks
- **THEN** it draws the single stride tick nearest the plot centre
- **AND** no label is clipped or overlapping
