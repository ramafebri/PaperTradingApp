# Charting Specification

## ADDED Requirements

### Requirement: Candle chart loading gate

A timeframe switch SHALL clear the candles in the same update that selects the interval, and SHALL keep the loading indicator until the chart for the selected interval has been prepared off the main thread and drawn. A live update inside the same interval SHALL NOT show the indicator again, and a failed load SHALL stop the indicator and show the chart error in the chart's space.

#### Scenario: Switch interval

- **WHEN** the user selects a different interval
- **THEN** the previous interval's candles are cleared immediately
- **AND** the indicator stays until the new payload has been prepared and drawn
- **AND** the previous chart is never shown once the indicator has gone

#### Scenario: Live tick in the same interval

- **WHEN** a live candle or a silent repaint updates the drawn interval
- **THEN** the indicator does not reappear

#### Scenario: Failed load

- **WHEN** loading fails
- **THEN** the indicator stops and the chart error is shown
- **AND** cached candles still render when they exist
