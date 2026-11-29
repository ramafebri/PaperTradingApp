# Charting Specification

## ADDED Requirements

### Requirement: Timestamped candle series and shared viewport

The candle chart SHALL key every candle and every lookup by candle open time rather than list index. Both panes SHALL render the whole series through one shared scroll and zoom state, SHALL use the interval duration as the x step, and SHALL draw the date labels once below the volume pane. A missing candle SHALL leave a gap rather than compress later candles.

#### Scenario: Volume colour after panning

- **GIVEN** a series with down candles away from the visible start
- **WHEN** the user pans so those candles are in view
- **THEN** each volume bar keeps its candle's colour at any scroll position

#### Scenario: Panes stay aligned

- **WHEN** the user pans or pinches either pane
- **THEN** volume bars stay the same width as the candle bodies and sit beneath them

#### Scenario: Missing candle

- **GIVEN** a series with one interval missing from the middle
- **WHEN** the chart is drawn
- **THEN** the gap remains instead of compressing the candles after it
