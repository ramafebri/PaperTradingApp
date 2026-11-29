# reliability Specification

## Purpose

How the app behaves when things go wrong: contained errors, user-facing messages, responsiveness, resource release, and the offline banner.

## Requirements

### Requirement: Graceful error and crash handling

The system SHALL contain expected operational failures at feature boundaries and surface recoverable states without corrupting persisted data. Unexpected failures within a recoverable background operation SHALL be isolated to the affected feature. A global uncaught-exception handler SHALL perform best-effort diagnostic logging only, and atomic persistence SHALL prevent partial trade commits regardless of process termination.

#### Scenario: Recoverable operation failure

- **WHEN** a market-data request, database operation, or order validation fails
- **THEN** the failure is caught at its feature boundary and surfaced as a recoverable error state
- **AND** the app remains running and previously persisted balances, ledger entries, and cached charts are unchanged

#### Scenario: Unexpected exception in a recoverable background operation

- **GIVEN** an unexpected exception occurs inside a defined coroutine or repository error boundary
- **WHEN** the boundary handles the failure
- **THEN** the failure is isolated to the affected feature and recorded for diagnostics
- **AND** that feature degrades to an explicit error or offline state instead of leaving the UI inconsistent

#### Scenario: Coroutine cancellation

- **WHEN** structured concurrency cancels an operation
- **THEN** `CancellationException` is rethrown to preserve cancellation semantics
- **AND** it is not swallowed or presented as an operational failure

#### Scenario: Fatal uncaught exception

- **WHEN** a fatal programming error escapes feature boundaries, including on the main thread
- **THEN** the global handler performs best-effort diagnostic logging without attempting unsafe continued UI execution
- **AND** the process may terminate, with no claim that every fatal error is recoverable
- **AND** atomic database behavior prevents a partial wallet mutation or orphaned ledger entry

#### Scenario: Failure during order submission

- **WHEN** a failure occurs while processing an order
- **THEN** the order either completes atomically or is rejected entirely
- **AND** no partial wallet mutation or orphaned ledger entry is persisted

### Requirement: Meaningful user-facing error messages

The system SHALL present error feedback in concise, non-technical language that explains what happened and what the user can do next. Diagnostic logs MAY contain exception details and stack traces, but user-facing states SHALL NOT expose them.

#### Scenario: Network or connectivity error

- **WHEN** market data cannot be loaded or the live connection drops
- **THEN** the UI shows a plain-language message such as "Connection lost" or "Prices unavailable"
- **AND** offers a retry action where retrying is meaningful

#### Scenario: Order rejection

- **WHEN** an order is rejected (insufficient funds, insufficient BTC, stale price, invalid amount)
- **THEN** the UI states the specific reason in user terms
- **AND** does not display raw exception messages, stack traces, or internal error codes

#### Scenario: Persistent error state

- **WHEN** an error state is active
- **THEN** the message remains visible until the condition resolves or the user dismisses it
- **AND** valid cached content remains accessible alongside the message

### Requirement: UI responsiveness (no ANR)

The system SHALL keep the main thread free of blocking work so the application never triggers an Android Not Responding (ANR) condition.

#### Scenario: Long-running work off the main thread

- **WHEN** network requests, database queries, decimal arithmetic on large datasets, or file I/O are performed
- **THEN** they execute on background dispatchers
- **AND** the UI remains responsive to input and renders at a stable frame rate

#### Scenario: Large dataset rendering

- **WHEN** a large candle history or long trade ledger is displayed
- **THEN** the UI uses lazy/paginated rendering rather than loading all items at once
- **AND** scrolling remains smooth without frame drops or freezes

#### Scenario: Lifecycle transitions under load

- **WHEN** the app is backgrounded, foregrounded, or rotated while data is loading or streaming
- **THEN** in-flight work is cancelled or scoped correctly
- **AND** the transition completes without blocking the main thread

### Requirement: Memory leak prevention

The system SHALL release resources and cancel ongoing work when they are no longer needed, so memory usage does not grow without bound across lifecycle events. One application-scoped market-data session SHALL own the shared WebSocket, reconnect work, ticker polling, and execution-freshness timer according to app foreground lifecycle rather than an individual screen.

#### Scenario: App foreground stream lifecycle

- **WHEN** the app is backgrounded or its market-data session is replaced
- **THEN** execution eligibility is invalidated immediately
- **AND** the shared WebSocket, reconnect work, ticker polling, and freshness timer are cancelled
- **AND** foregrounding creates one new session rather than stacking duplicate subscriptions

#### Scenario: Screen and navigation lifecycle

- **WHEN** a screen is destroyed, rotated, or navigated away from while the app remains foregrounded
- **THEN** its UI collectors, listeners, and obsolete screen-scoped work are cleared
- **AND** the application-level market-data stream remains connected
- **AND** no reference to the destroyed UI is retained by repositories, engines, or singletons

#### Scenario: Repeated reconnects and interval switches

- **WHEN** the user switches chart intervals or the connection reconnects repeatedly
- **THEN** obsolete chart requests and subscriptions are cancelled before new ones start without cancelling the shared one-minute price stream for an interval change
- **AND** memory usage stays bounded rather than growing with each cycle

### Requirement: Connectivity banner

The system SHALL observe device connectivity at the application level and SHALL show one red "No Internet Connection" banner above every screen while the device has no network. The banner SHALL appear without navigation, persist across screen changes, and disappear when connectivity returns. Connectivity SHALL remain distinct from the WebSocket session and price freshness, and the banner SHALL NOT by itself authorise execution.

#### Scenario: Airplane mode

- **WHEN** the device loses network connectivity on any screen
- **THEN** the banner appears above the current screen
- **AND** navigating to another screen keeps it visible

#### Scenario: Connectivity restored

- **WHEN** the device regains connectivity
- **THEN** the banner disappears

#### Scenario: Launch offline

- **GIVEN** the app starts with no network
- **THEN** the banner is visible from the first frame
- **AND** any cached chart, balances, and history remain readable
