# Market Data Specification

## ADDED Requirements

### Requirement: Live order book from the partial-book stream

The system SHALL subscribe to `wss://data-stream.binance.vision/ws/btcusdt@depth20@100ms` and SHALL
treat every frame as the complete top of book at that frame's `lastUpdateId`. Frames carry
`lastUpdateId`, `bids` and `asks` and no event type, symbol or event time; the system SHALL NOT
require fields that the stream does not send.

The system SHALL replace the displayed book with each accepted frame, SHALL keep at most 20 levels
per side, and SHALL NOT fetch a REST depth snapshot, reconcile update ranges, or merge levels from
one frame into the next.

The system SHALL validate each frame at the data boundary and SHALL reject the whole frame when
`lastUpdateId` is missing or unparsable, a side is missing, a price is unparsable or not positive, a
quantity is negative, prices repeat or are out of order on a side, or both sides are empty. A
rejected frame SHALL leave the previous book in place and SHALL NOT throw.

#### Scenario: Frame accepted

- **WHEN** a partial-book frame arrives while the app is foregrounded
- **AND** its payload satisfies the validation rules
- **THEN** the displayed book becomes exactly that frame within the same update
- **AND** a level absent from the new frame is gone from the panel
- **AND** no REST request is made

#### Scenario: Level leaves the top of book

- **WHEN** a frame omits a price that the previous frame contained
- **THEN** that level disappears instead of persisting

#### Scenario: Frame rejected

- **WHEN** a frame has a malformed payload or violates the validation rules
- **THEN** only that frame is ignored
- **AND** the previous book remains displayed
- **AND** nothing is written to the wallet, ledger or execution eligibility

#### Scenario: Unusable payload keeps arriving

- **WHEN** ten consecutive frames cannot be accepted
- **THEN** the socket session is abandoned and reconnected with the existing backoff
- **AND** the panel shows the loading rows while reconnecting

#### Scenario: Reconnect

- **WHEN** a socket session starts, closes or is replaced
- **THEN** the first accepted frame of the new session is applied regardless of earlier update ids
- **AND** the panel never mixes levels from two sessions

### Requirement: Order book silence is visible

The system SHALL show the book as ready only while frames keep arriving. When no frame has been
accepted for five seconds, the system SHALL replace the book with `Failed to load` /
`Order book is not updating`, and SHALL restore the book on the next accepted frame. The system
SHALL reset the panel to the loading rows when the app backgrounds or the stream disconnects.

The order book SHALL remain display-only: no book value SHALL influence `canSubmitOrder`, the
execution price, or portfolio valuation.

#### Scenario: Stream goes silent

- **GIVEN** a ready book
- **WHEN** five seconds pass without an accepted frame while the app is foregrounded
- **THEN** the panel shows `Order book is not updating`
- **AND** execution eligibility is unchanged

#### Scenario: Stream resumes

- **WHEN** a valid frame arrives after a silent period
- **THEN** the panel shows the new book without a manual refresh

#### Scenario: Background and resume

- **WHEN** the app backgrounds
- **THEN** the panel shows the loading rows
- **WHEN** the app returns to the foreground
- **THEN** a live book appears within about one frame and no level from before the pause survives
