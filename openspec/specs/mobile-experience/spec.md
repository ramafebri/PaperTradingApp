# mobile-experience Specification

## Purpose

What the user sees and does on Android and iOS: screen composition, navigation, order entry, cash management, history, feedback, and lifecycle-aware trading safety.

## Requirements

### Requirement: Shared business logic and native presentation

The system SHALL provide all domain, data, persistence, and session behavior in the `sharedLogic` Kotlin Multiplatform module targeting Android and iOS. Android SHALL use Compose in `app`; iOS SHALL use SwiftUI in `iosApp`. Neither UI layer SHALL duplicate trading, portfolio, or market-data rules.

#### Scenario: Shared behavior review

- **WHEN** an order or portfolio calculation is performed on either platform
- **THEN** the same shared domain rules determine the result
- **AND** the native UI does not independently implement wallet mutations

#### Scenario: iOS integration

- **WHEN** the iOS app starts or presents simulator state
- **THEN** it consumes the exported `SharedLogic` framework
- **AND** SwiftUI observes the shared state for the live price and balances and toggles foreground state
- **AND** it has no trading UI and dispatches no intents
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

#### Scenario: Order submission

- **WHEN** the user taps the Buy or Sell action with a valid ticket
- **THEN** the order is submitted immediately, with no confirmation step
- **AND** submission controls stay disabled until the commit finishes

### Requirement: Market screen

The system SHALL display a Market screen as the primary view with live price, chart, and quick trade access.

#### Scenario: Market screen layout

- **WHEN** the Market screen is displayed
- **THEN** it shows the BTC/USD pair identity at the top
- **AND** the active price is prominently displayed with live/stale indicator
- **AND** the signed 24-hour percentage, 24-hour high, low, base-asset volume, and quote volume are displayed with their last update timestamp and any independent stale/unavailable state
- **AND** a candlestick chart with a volume pane fills the central area
- **AND** an interval selector offers 1m, 15m, 1h, 1d, 1w, and 1M above the chart
- **AND** Buy and Sell buttons sit below the chart
- **AND** an Order Book tab and a Trades tab share the panel below the buttons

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

The system SHALL display a Trade screen for order entry with a side selector, an order-type selector, order inputs that derive from each other, presets, a submit action, a stacked order book, and an open-orders section.

#### Scenario: Trade screen layout

- **WHEN** the Trade screen is displayed
- **THEN** it shows a Buy/Sell segmented control at the top
- **AND** an order-type selector showing the current type
- **AND** a price field and a total field when the type is Limit
- **AND** an amount/quantity field for both types
- **AND** 25%, 50%, and Max preset buttons below the inputs
- **AND** an available balance row and a full-width Buy BTC or Sell BTC action
- **AND** the stacked order book beside the form and the open-orders section below it

#### Scenario: Buy/Sell toggle

- **WHEN** the user switches between Buy and Sell
- **THEN** the toggle animates the selection
- **AND** the available balance updates to show USD for Buy, BTC for Sell
- **AND** the action button color matches the side (green for Buy, red for Sell)

#### Scenario: Market order input

- **WHEN** the type is Market
- **THEN** only a USD amount is entered; for Buy it is the USD to debit, for Sell it is the live USD value of BTC to sell
- **AND** only numeric input with up to 2 decimal places is accepted
- **AND** the estimated BTC quantity updates in real-time
- **AND** an invalid amount shows an inline error

#### Scenario: Limit order input

- **WHEN** the type is Limit
- **THEN** the user enters a USD limit price and a BTC quantity or USD total
- **AND** editing the price or quantity recomputes the total, and editing the total recomputes the quantity
- **AND** the submit action stays disabled until the price, quantity, and total are valid and affordable

#### Scenario: Preset selection

- **WHEN** the user taps 25%, 50%, or Max
- **THEN** the amount field is populated with the calculated value
- **AND** the value is floored to whole cents so it never exceeds the available balance
- **AND** the user can still edit the amount before submitting

#### Scenario: Order type selection

- **WHEN** the user opens the order-type selector
- **THEN** Market and Limit are offered and the current type is marked
- **AND** choosing one updates the visible fields without changing the selected side

#### Scenario: Actual fill after submission

- **WHEN** the user submits a valid ticket
- **THEN** submission controls remain disabled while the serialized executor commits
- **AND** a market fill may use a newer eligible price than the one on screen
- **AND** a limit order rests instead of filling immediately
- **AND** the UI displays the actual committed price and quantity for a market fill

### Requirement: Portfolio screen

The system SHALL display a Portfolio screen with one derived valuation, balances and reserved amounts, position metrics, a year-to-date equity curve, year-to-date statistics, and entry points to Top Up and Withdraw.

#### Scenario: Portfolio screen layout

- **WHEN** the Portfolio screen is displayed
- **THEN** it shows total portfolio value at the top
- **AND** USD and BTC balances are displayed as cards, with reserved amounts shown separately
- **AND** average entry price, unrealized PnL, realized PnL, and the unrealized PnL percentage are shown in a metrics section
- **AND** a year-to-date equity curve and order, volume, and win-rate statistics are shown
- **AND** Top Up and Withdraw actions are available
- **AND** all values are labeled with USD, not USDT

#### Scenario: Equity curve

- **WHEN** persisted equity points exist
- **THEN** the curve plots them and adds at most one live point every five seconds while the valuation is live
- **AND** a top-up or withdrawal moves the line
- **AND** no live point is added while the valuation is stale or unavailable

#### Scenario: Year-to-date statistics

- **WHEN** year-to-date statistics are available
- **THEN** order count, traded volume in USD, wins, losses, and win rate are shown
- **AND** win rate shows a dash when no trade has been closed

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

The system SHALL display a History screen with a list of trades, newest first.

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

The system SHALL reevaluate market connectivity and order eligibility across app lifecycle transitions. The application SHALL own one foreground-scoped market-data stream independently of individual screens, and an in-flight submission's identifier SHALL survive UI restoration so a retry cannot commit twice.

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
- **AND** the restored submission identifier cannot produce a second fill

#### Scenario: Retry after restoration

- **GIVEN** a submission identifier may already have a committed trade
- **WHEN** its submission is retried after UI restoration
- **THEN** the repository returns the original committed fill without changing balances or appending another ledger entry
- **AND** an uncommitted ticket still requires a current eligible execution snapshot

### Requirement: Trade screen layout and open orders

The Trade screen SHALL place the order form and a stacked order book side by side, with the open-orders section below. The open-orders section SHALL list each resting order with side, limit price, BTC quantity, USD value, and Modify and Cancel actions, SHALL offer Cancel all, and SHALL show an empty state when no order rests.

#### Scenario: Resting order listed

- **WHEN** an open limit order exists
- **THEN** the open-orders section lists its side, limit price, BTC quantity, and USD value
- **AND** it offers Modify and Cancel

#### Scenario: Cancel all

- **WHEN** the user taps Cancel all
- **THEN** every open order is cancelled and its reservation released
- **AND** the section shows its empty state

#### Scenario: No open orders

- **WHEN** no limit order rests
- **THEN** the open-orders section shows an empty state instead of a list

#### Scenario: Restart

- **WHEN** the process restarts with resting orders
- **THEN** those orders are listed again from persisted state

### Requirement: Cash management screens

The system SHALL present Top Up and Withdraw as full-screen forms reachable from the Portfolio screen. Each SHALL show the current available USD balance, a USD amount field, a confirmation action disabled until the amount is valid, and a close action that dismisses the form without changing the wallet.

#### Scenario: Open and close

- **WHEN** the user chooses Top Up or Withdraw on the Portfolio screen
- **THEN** the corresponding form replaces the screen content with the bottom navigation still visible
- **AND** closing it returns to the Portfolio screen and leaves the wallet unchanged

#### Scenario: Confirm action state

- **WHEN** the entered amount is empty, malformed, zero, or for a withdrawal above the available balance
- **THEN** the confirm action is disabled

### Requirement: History filtering and paging

The system SHALL page the append-only trade ledger by ledger id, newest first, and SHALL filter the displayed entries by side (All, Buy, Sell) without another database read. The screen SHALL name the active filter in its empty state and SHALL keep loaded entries visible when a page fails.

#### Scenario: Filter by side

- **WHEN** the user chooses All, Buy, or Sell
- **THEN** only matching loaded entries are shown
- **AND** the choice survives screen recreation

#### Scenario: Load an older page

- **WHEN** the list nears its end and an older page exists
- **THEN** the next page is appended without replacing the loaded entries
- **AND** no further page is requested when the ledger is exhausted

#### Scenario: Empty or failed page

- **WHEN** no entry matches the active filter
- **THEN** the empty state names that filter
- **WHEN** a page fails
- **THEN** the loaded entries stay visible with an error
