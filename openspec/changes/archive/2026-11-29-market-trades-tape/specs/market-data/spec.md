# Market Data Specification

## ADDED Requirements

### Requirement: Aggregate-trade tape

The Market screen SHALL offer an Order Book tab and a Trades tab. The Trades tab SHALL show the newest 20 aggregate prints, newest first, with time, USD price, and USD amount, tinted by the aggressor side, and exactly as many rows as the order-book depth. The tape SHALL clear on disconnect and SHALL show a waiting caption while the stream is down. Every print SHALL carry a validated quantity and aggressor side; a malformed frame SHALL be dropped without ending the stream.

#### Scenario: Print arrives

- **WHEN** an aggregate print with a valid quantity and aggressor side arrives
- **THEN** it is shown at the top of the tape with its time, price, and USD amount

#### Scenario: Disconnect

- **WHEN** the trade stream disconnects
- **THEN** the tape clears
- **AND** a waiting caption is shown until the stream reconnects

#### Scenario: Malformed print

- **GIVEN** a frame with a missing or non-positive quantity, or a non-boolean aggressor flag
- **WHEN** the parser reads it
- **THEN** the frame is dropped and the stream continues
