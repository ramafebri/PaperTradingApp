# market-data Specification

## Purpose

How public Binance market data enters the app: candlestick loading and caching, live price streaming, 24-hour statistics, order-book depth, the aggregate-trade tape, and the freshness rules that decide whether a price may authorize execution.

## Requirements

### Requirement: Historical candlestick loading

The system SHALL load the 500 most recent BTCUSDT historical K-lines from `GET https://data-api.binance.vision/api/v3/klines` using the selected interval and SHALL present the quote currency as USD.

The system SHALL validate the complete REST response before applying it to domain state or cache, rejecting an invalid refresh as a whole and retaining the previous valid cache.

#### Scenario: Initial successful load

- **GIVEN** a new app session with network access
- **WHEN** the simulator opens
- **THEN** it requests the `1m` interval by default
- **AND** displays a loading state until data is available
- **AND** renders validated candles in ascending open-time order

#### Scenario: Supported interval selection

- **WHEN** the user selects `1m`, `15m`, `1h`, `1d`, `1w`, or `1M`
- **THEN** the app requests and displays candles for that interval
- **AND** clearly identifies the selected interval

#### Scenario: Obsolete interval response

- **GIVEN** a request for an earlier selected interval completes late
- **WHEN** another interval is already selected
- **THEN** the obsolete response does not replace the current chart

#### Scenario: Candle validation rules

- **WHEN** a candle is validated
- **THEN** it has finite positive OHLC prices, non-negative volume, and coherent positive timestamps with close time after open time and compatibility with the selected interval
- **AND** `high >= open`, `high >= close`, `low <= open`, `low <= close`, and `high >= low`
- **AND** accepted candles are sorted by ascending open time
- **AND** identical duplicate candles may be deduplicated by open time, while conflicting candles for the same open time invalidate the refresh

#### Scenario: Invalid REST refresh

- **GIVEN** a REST response contains a malformed item, invalid numeric value, invalid timestamp, invalid OHLC relationship, or conflicting duplicate open time
- **WHEN** the response is validated
- **THEN** the entire refresh is rejected without applying a partial response
- **AND** the previous valid cache is retained
- **AND** the invalid response does not enable trading or update portfolio valuation

### Requirement: Candle time labeling

The system SHALL label intraday (`1m`, `15m`, `1h`) candles with device-local time of day, `1d` candles by their UTC open date, `1w` candles by week start date, and `1M` candles by month and year.

#### Scenario: Daily candle label

- **WHEN** a `1d` candle is displayed
- **THEN** its label is the UTC date of its open time, matching Binance's UTC-aligned day boundary
- **AND** intraday candles show device-local time of day

#### Scenario: Weekly candle label

- **WHEN** a `1w` candle is displayed
- **THEN** its label shows the week start date in `MMM dd, yyyy` format (e.g., "Jan 01, 2024")

#### Scenario: Monthly candle label

- **WHEN** a `1M` candle is displayed
- **THEN** its label shows the month and year in `MMM yyyy` format (e.g., "Jan 2024")

### Requirement: Live WebSocket price

The system SHALL subscribe to `wss://data-stream.binance.vision/ws/btcusdt@kline_1m` and use each accepted kline event's close value as the active execution-price candidate. The system SHALL ignore invalid, older, duplicate, or conflicting events without updating active price, freshness, chart, or cache.

#### Scenario: Live tick received

- **WHEN** a valid WebSocket kline event arrives while the app is foregrounded
- **THEN** the active price updates without a REST request
- **AND** the current `1m` candle is created or updated from that event
- **AND** the price is marked live only if it satisfies freshness rules

#### Scenario: Non-1m chart selected

- **WHEN** a valid one-minute WebSocket event arrives for a `15m`, `1h`, or `1d` chart
- **THEN** the active price updates
- **AND** the event is not inserted as a complete candle for the selected interval

#### Scenario: WebSocket event validation

- **WHEN** a kline event is validated
- **THEN** it identifies `BTCUSDT` and `1m`, has finite positive OHLC prices with valid OHLC relationships, and has coherent positive timestamps with close time after open time
- **AND** source-event and candle-open times are nondecreasing within the session

#### Scenario: Invalid WebSocket event

- **WHEN** an event has the wrong symbol or interval, malformed data, invalid numeric values or timestamps, invalid OHLC relationships, or obsolete ordering
- **THEN** only that event is ignored without crashing
- **AND** it does not update active price, freshness, chart, cache, or portfolio valuation

### Requirement: Display-only 24-hour statistics

The system SHALL load `priceChangePercent` from `GET https://data-api.binance.vision/api/v3/ticker/24hr?symbol=BTCUSDT` on launch, foregrounding, and every 60 seconds while foregrounded. It SHALL display the signed percentage and direction color with the last successful update timestamp. These statistics SHALL NOT participate in order execution or portfolio accounting, and ticker freshness SHALL remain independent of execution-price freshness.

#### Scenario: Statistics refresh

- **WHEN** a ticker refresh succeeds
- **THEN** the signed 24-hour percentage and its direction color are updated
- **AND** the last successful update timestamp is retained with the in-memory statistics

#### Scenario: Statistics unavailable or stale

- **WHEN** a ticker refresh fails or foreground recovery is awaiting a new response
- **THEN** retained statistics are marked stale with their timestamp, or unavailable when none exists
- **AND** a live execution price uses neutral coloring rather than implying a current 24-hour direction
- **AND** otherwise eligible trading remains enabled
- **AND** execution and portfolio accounting are unchanged

### Requirement: Price freshness and execution eligibility

The system SHALL distinguish displaying a last-known price from authorizing execution. A fresh price SHALL be no more than 10 seconds old by monotonic local receive time and SHALL belong to the current foreground WebSocket session. Freshness SHALL be re-evaluated on a 1-second periodic timer while the app is foregrounded. The executor SHALL capture the latest accepted eligible tick at execution start and use that immutable snapshot throughout the trade transaction.

#### Scenario: Trading becomes available

- **GIVEN** the current WebSocket session is connected and foregrounded
- **WHEN** its first valid tick arrives
- **THEN** order entry may be enabled, subject to wallet and input validation

#### Scenario: Tick becomes too old

- **GIVEN** no valid tick has arrived for more than 10 seconds
- **WHEN** freshness is evaluated
- **THEN** the price is marked stale and Buy/Sell execution is disabled even if no disconnect callback occurred

#### Scenario: Clock discipline

- **WHEN** freshness is evaluated or a tick is captured for execution
- **THEN** only monotonic local receive time determines age
- **AND** source-event and wall-clock timestamps serve ordering, display, and audit only, never extending or fabricating execution freshness

#### Scenario: Connection lost or app backgrounded

- **WHEN** the WebSocket disconnects, times out, is replaced, or the app backgrounds
- **THEN** execution is disabled immediately
- **AND** the last-known price cannot authorize another order

#### Scenario: Connection restored

- **WHEN** the WebSocket reconnects but has not delivered a valid tick
- **THEN** execution remains disabled
- **AND** the first valid tick in the new session restores execution eligibility

### Requirement: Cached and unavailable market states

The system SHALL cache validated candles by symbol and interval, retaining at most the 500 newest candles per symbol-interval pair, and SHALL preserve useful read-only behavior during network failures.

#### Scenario: Cached chart available offline

- **GIVEN** candles for the selected interval were cached previously
- **WHEN** REST loading fails or the device is offline
- **THEN** the cached chart remains visible with a clear stale/offline indicator
- **AND** wallet balances and trade history remain accessible

#### Scenario: No chart data available

- **GIVEN** no cached candles exist for the selected interval
- **WHEN** loading fails
- **THEN** the chart shows a retryable error/empty state rather than fabricated data

#### Scenario: No current valuation price

- **WHEN** no usable current price exists
- **THEN** total portfolio value and unrealized PnL are marked unavailable or explicitly stale
- **AND** persisted USD/BTC balances remain visible without implying a live valuation

### Requirement: Live order book from the partial-book stream

The system SHALL subscribe to `wss://data-stream.binance.vision/ws/btcusdt@depth20@100ms` and SHALL treat every frame as the complete top of book at that frame's `lastUpdateId`. Frames carry `lastUpdateId`, `bids` and `asks` and no event type, symbol or event time; the system SHALL NOT require fields that the stream does not send.

#### Scenario: Subscription

- **WHEN** the app is foregrounded
- **THEN** it subscribes to the depth-20 stream
- **AND** each frame is read as a complete book rather than a delta

### Requirement: Book replaced per accepted frame

The system SHALL replace the displayed book with each accepted frame, SHALL keep at most 20 levels per side, and SHALL NOT fetch a REST depth snapshot, reconcile update ranges, or merge levels from one frame into the next.

#### Scenario: Frame accepted

- **WHEN** a partial-book frame arrives while the app is foregrounded
- **AND** its payload satisfies the validation rules
- **THEN** the displayed book becomes exactly that frame within the same update
- **AND** a level absent from the new frame is gone from the panel
- **AND** no REST request is made

#### Scenario: Level leaves the top of book

- **WHEN** a frame omits a price that the previous frame contained
- **THEN** that level disappears instead of persisting

### Requirement: Order-book frame validation

The system SHALL validate each frame at the data boundary and SHALL reject the whole frame when `lastUpdateId` is missing or unparsable, a side is missing, a price is unparsable or not positive, a quantity is negative, prices repeat or are out of order on a side, or both sides are empty. A rejected frame SHALL leave the previous book in place and SHALL NOT throw.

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

The system SHALL show the book as ready only while frames keep arriving. When no frame has been accepted for five seconds, the system SHALL replace the book with `Failed to load` / `Order book is not updating`, and SHALL restore the book on the next accepted frame. The system SHALL reset the panel to the loading rows when the app backgrounds or the stream disconnects.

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

### Requirement: Order book is display-only

No order-book value SHALL influence `canSubmitOrder`, the execution price, or portfolio valuation.

#### Scenario: Book never authorizes trading

- **GIVEN** a book showing deep liquidity at the current price
- **WHEN** execution eligibility is evaluated
- **THEN** no book value participates in the decision

### Requirement: Order-book level quantities

The order book SHALL display the resting quantity of each level in BTC next to its USD price on both sides, on the Market and Trade screens, with up to eight decimals and trailing zeros trimmed. A side shorter than the requested depth SHALL pad with empty rows rather than shifting the layout.

#### Scenario: Satoshi-level quantity

- **WHEN** a level holds `0.00000001` BTC
- **THEN** it renders as `0.00000001` and is not truncated to `0.00001`

#### Scenario: Short side

- **GIVEN** a side with fewer levels than the requested depth
- **WHEN** the book is drawn
- **THEN** the missing rows stay blank and the layout does not shift

### Requirement: 24-hour high, low, and volume statistics

The Market header SHALL display the 24-hour high, 24-hour low, base-asset volume in BTC, and quote volume in USD from the existing ticker response, with compact USD notation for large volumes. The figures SHALL show a placeholder until the first response, keep the last values greyed on a failed refresh, and SHALL NOT change execution eligibility.

#### Scenario: Values present

- **WHEN** a ticker response has been received
- **THEN** the four figures render beside the price with grouped USD prices and a labelled BTC volume
- **AND** the quote volume never shows `USDT`

#### Scenario: Pending first response

- **WHEN** no ticker response has arrived
- **THEN** the figures show a placeholder

#### Scenario: Failed refresh

- **WHEN** a refresh fails
- **THEN** the last figures stay visible and greyed
- **AND** trading eligibility is unchanged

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
