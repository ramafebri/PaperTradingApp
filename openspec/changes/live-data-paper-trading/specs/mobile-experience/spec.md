# Mobile Experience Specification

## ADDED Requirements

### Requirement: Shared business logic and native presentation

The system SHALL provide all domain, data, persistence, and session behavior in the `sharedLogic` Kotlin Multiplatform module targeting Android and iOS. Android SHALL use Compose in `app`; iOS SHALL use SwiftUI in `iosApp`. Neither UI layer SHALL duplicate trading, portfolio, or market-data rules.

#### Scenario: Shared behavior review

- **WHEN** an order or portfolio calculation is performed on either platform
- **THEN** the same shared domain rules determine the result
- **AND** the native UI does not independently implement wallet mutations

#### Scenario: iOS integration

- **WHEN** the iOS app starts or presents simulator state
- **THEN** it consumes the exported `SharedLogic` framework
- **AND** SwiftUI observes shared state and dispatches shared intents through native-friendly adapters
- **AND** platform networking, database, clock, and lifecycle capabilities are supplied by `sharedLogic/iosMain`

### Requirement: Binance-inspired visual design

The system SHALL use a dark-themed visual design inspired by Binance's trading interface, adapted for simplicity and the paper-trading context.

#### Scenario: Color scheme

- **WHEN** the app renders any screen
- **THEN** the background is dark (`#0B0E11` primary, `#1E2329` secondary)
- **AND** buy/long actions use green (`#0ECB81`)
- **AND** sell/short actions use red (`#F6465D`)
- **AND** text is primarily white (`#FFFFFF`) with secondary text in gray (`#848E9C`)
- **AND** accent elements use Binance yellow (`#F0B90B`) sparingly for highlights

#### Scenario: Typography

- **WHEN** displaying prices, balances, or numeric values
- **THEN** monospace or tabular figures are used for alignment
- **AND** large prices use bold weight with 2 decimal places for USD, 8 for BTC

#### Scenario: Component styling

- **WHEN** rendering buttons, cards, or input fields
- **THEN** they follow Binance's rounded rectangle style with subtle borders
- **AND** cards use elevated dark surfaces (`#1E2329`) with 8dp corner radius
- **AND** primary action buttons use solid green/red fills with white text

### Requirement: Multi-screen navigation architecture

The system SHALL organize the simulator into four main screens accessible via bottom navigation, with the Market screen as the default launch destination.

#### Scenario: Screen structure

- **WHEN** the app launches
- **THEN** the Market screen is displayed by default
- **AND** a bottom navigation bar provides access to Market, Trade, Portfolio, and History screens

#### Scenario: Navigation between screens

- **WHEN** the user selects a bottom navigation item
- **THEN** the corresponding screen replaces the current view
- **AND** the selected tab is highlighted with Binance yellow (`#F0B90B`)
- **AND** unselected tabs use gray (`#848E9C`)

#### Scenario: Deep navigation

- **WHEN** the user taps Buy or Sell from the Market screen
- **THEN** the Trade screen opens with the corresponding side pre-selected
- **AND** the bottom navigation remains visible

#### Scenario: Order confirmation modal

- **WHEN** the user proceeds with a valid order amount
- **THEN** a confirmation modal displays over the Trade screen
- **AND** the modal shows side, USD amount, estimated BTC quantity, and estimated execution price, labeled as indicative
- **AND** the background is dimmed and non-interactive

### Requirement: Market screen

The system SHALL display a Market screen as the primary view with live price, chart, and quick trade access.

#### Scenario: Market screen layout

- **WHEN** the Market screen is displayed
- **THEN** it shows the BTC/USD pair identity at the top
- **AND** the active price is prominently displayed with live/stale indicator
- **AND** the signed 24-hour percentage, its last update timestamp, and any independent stale/unavailable state are displayed
- **AND** a candlestick chart fills the central area
- **AND** interval selector (1m, 15m, 1h, 1d) is positioned above the chart
- **AND** Buy and Sell buttons are anchored at the bottom

#### Scenario: Price display

- **WHEN** the execution price is live and current 24-hour statistics are available
- **THEN** the price is displayed in large bold text with a green/red color indicating the signed 24-hour percentage direction
- **AND** a "Live" badge or indicator is visible
- **AND** the quote currency is labeled USD, not USDT

#### Scenario: Statistics unavailable while price is live

- **WHEN** the execution price remains live but 24-hour statistics are stale or unavailable
- **THEN** the statistics show their stale timestamp or an unavailable state independently
- **AND** the live price uses neutral coloring rather than implying a current direction
- **AND** otherwise eligible trading remains enabled

#### Scenario: Stale price display

- **WHEN** market data is stale or unavailable
- **THEN** the price is grayed out or marked with a "Stale" indicator
- **AND** the last update timestamp is shown
- **AND** Buy/Sell buttons are disabled

#### Scenario: Chart interaction

- **WHEN** the user selects a different interval
- **THEN** the chart updates to show candles for that interval
- **AND** the selected interval is highlighted
- **AND** a loading state is shown during data fetch

### Requirement: Trade screen

The system SHALL display a Trade screen for order entry with amount input, presets, and order review.

#### Scenario: Trade screen layout

- **WHEN** the Trade screen is displayed
- **THEN** it shows Buy/Sell toggle at the top
- **AND** the current price is displayed for reference
- **AND** a USD amount input field is centered
- **AND** 25%, 50%, and Max preset buttons are below the input
- **AND** available balance is shown below the presets
- **AND** a Review Order button is at the bottom

#### Scenario: Buy/Sell toggle

- **WHEN** the user switches between Buy and Sell
- **THEN** the toggle animates the selection
- **AND** the available balance updates to show USD for Buy, BTC for Sell
- **AND** the Review Order button color matches the side (green for Buy, red for Sell)

#### Scenario: Amount input

- **WHEN** the user enters an amount
- **THEN** only numeric input with up to 2 decimal places is accepted
- **AND** the estimated BTC quantity updates in real-time
- **AND** invalid amounts show an error message

#### Scenario: Preset selection

- **WHEN** the user taps 25%, 50%, or Max
- **THEN** the amount field is populated with the calculated value
- **AND** the value is floored to 2 decimal places
- **AND** the user can still edit the amount before reviewing

#### Scenario: Order review modal

- **WHEN** the user taps Review Order with a valid amount
- **THEN** a modal displays side, USD amount, estimated BTC quantity, and estimated execution price
- **AND** the quote is labeled indicative
- **AND** the modal has Confirm and Cancel buttons
- **AND** Confirm executes the order, Cancel dismisses the modal

#### Scenario: Actual fill after confirmation

- **WHEN** the user confirms the review
- **THEN** submission controls remain disabled while the serialized executor captures its price and commits
- **AND** the actual fill may use a newer eligible price than the indicative review quote
- **AND** the UI displays the actual committed price and quantity after success

### Requirement: Portfolio screen

The system SHALL display a Portfolio screen with balances, valuation, and PnL metrics.

#### Scenario: Portfolio screen layout

- **WHEN** the Portfolio screen is displayed
- **THEN** it shows total portfolio value at the top
- **AND** USD and BTC balances are displayed as cards
- **AND** average entry price, unrealized PnL, and realized PnL are shown in a metrics section
- **AND** all values are labeled with USD, not USDT

#### Scenario: Portfolio valuation

- **WHEN** a valid live price is available
- **THEN** total portfolio value = USD balance + (BTC balance × current price)
- **AND** the value updates in real-time with price ticks
- **AND** the valuation is marked as live

#### Scenario: Stale valuation

- **WHEN** no valid live price is available
- **THEN** the total portfolio value is marked as stale or unavailable
- **AND** the last known price timestamp is displayed
- **AND** balances remain visible but valuation is not presented as current

#### Scenario: PnL display

- **WHEN** the user has an open BTC position
- **THEN** unrealized PnL is displayed with green for profit, red for loss
- **AND** average entry price is shown
- **AND** realized PnL is cumulative and always visible

### Requirement: History screen

The system SHALL display a History screen with a chronological list of all trades.

#### Scenario: History screen layout

- **WHEN** the History screen is displayed
- **THEN** it shows a scrollable list of trade entries
- **AND** each entry displays side (Buy/Sell), USD amount, BTC quantity, execution price, and timestamp
- **AND** entries are sorted newest-first
- **AND** an empty state is shown when no trades exist

#### Scenario: Trade entry display

- **WHEN** a trade entry is displayed
- **THEN** Buy entries use green accents, Sell entries use red accents
- **AND** the timestamp is formatted in device-local time
- **AND** the entry shows the execution price at the time of trade

### Requirement: Clear simulator state and feedback

The system SHALL display BTC/USD identity, active price and status, selected chart interval, wallet balances, portfolio metrics, order controls, and trade history with explicit loading and error feedback.

#### Scenario: Live session

- **WHEN** market data is live
- **THEN** the UI distinguishes the live price from stale data
- **AND** formats the quote currency as USD rather than USDT

#### Scenario: Offline or stale session

- **WHEN** execution is unavailable because pricing is offline, stale, or not yet received
- **THEN** a visible banner or equivalent status explains that trading requires live prices
- **AND** Buy/Sell submission controls are disabled
- **AND** cached chart, balances, and trade ledger remain accessible

#### Scenario: Recoverable failure

- **WHEN** a market-data request fails
- **THEN** the user receives concise non-technical feedback and a retry path
- **AND** an error does not erase valid persisted local state

### Requirement: Lifecycle-aware trading safety

The system SHALL reevaluate market connectivity and order eligibility across app lifecycle transitions. The application SHALL own one foreground-scoped market-data stream independently of individual screens, and SHALL retain a review's `local_order_id` in saved UI state rather than relying on back-stack restoration alone.

#### Scenario: Background and resume

- **GIVEN** an order screen was open before backgrounding
- **WHEN** the app backgrounds
- **THEN** execution eligibility is invalidated immediately and the shared stream, polling, reconnect, and freshness work is cancelled
- **WHEN** the app returns to the foreground
- **THEN** a new session is created without reusing prior price freshness
- **AND** a new valid tick is required before submission can proceed

#### Scenario: Rotation, navigation, or view recreation

- **WHEN** UI state is recreated or the user navigates while the app remains foregrounded
- **THEN** persisted balances and committed trades are not duplicated or reset
- **AND** screen collectors are released without disconnecting the application-level stream
- **AND** the review's retained `local_order_id` cannot produce a second fill

#### Scenario: Retry after restored review

- **GIVEN** a review identifier may already have a committed trade
- **WHEN** its submission is retried after UI restoration
- **THEN** the repository returns the original committed fill without changing balances or appending another ledger entry
- **AND** an uncommitted review still requires a current eligible execution snapshot
