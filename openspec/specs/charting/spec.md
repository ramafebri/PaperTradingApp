# charting Specification

## Purpose

How the candle and equity charts turn market data into a readable plot: date-axis ticks, value-axis scale, a shared scroll and zoom viewport, off-main-thread chart preparation, and the candle volume pane.

## Requirements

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

### Requirement: Candle volume pane

The Market screen SHALL draw one volume bar per candle in a pane directly below the price pane and above the date axis, sized by the candle's base-asset volume. A bar SHALL be green for an up candle, red for a down candle, and neutral for a doji. Volume SHALL be display-only and SHALL NOT affect execution.

#### Scenario: Bars follow their candles

- **WHEN** the chart is drawn at any scroll position
- **THEN** each bar uses its candle's colour and sits under its candle body

#### Scenario: Empty or zero volume

- **GIVEN** an empty candle list, an all-zero volume series, or a zero-volume current candle
- **WHEN** the chart is drawn
- **THEN** no pane crashes and no axis degenerates
