<div align="center">

# PaperTradingApp

### Trade Bitcoin with real market data. Risk nothing.

A native Android trading terminal that streams live Bitcoin prices, executes every order locally,
and keeps an audit-grade record of every decision — without a brokerage account, API keys, or a
single dollar at risk.

![Kotlin](https://img.shields.io/badge/Kotlin-2.4.21-7F52FF?logo=kotlin&logoColor=white)
![Android](https://img.shields.io/badge/Android-24%2B-3DDC84?logo=android&logoColor=white)
![Status](https://img.shields.io/badge/status-pre--launch-orange)
![License](https://img.shields.io/badge/license-Apache%202.0-blue)

[App screenshots](#app-screenshots) · [The pitch](#the-pitch) · [What's built](#whats-built) · [Architecture](#under-the-hood) · [Run it](#run-it) · [Roadmap](#roadmap)

</div>

---

## App screenshots

| Market | Trade | Portfolio | History |
| :---: | :---: | :---: | :---: |
| [![Market screen](screenshots/thumbs/MarketScreen.png)](screenshots/MarketScreen.png) | [![Trade screen](screenshots/thumbs/TradeScreen.png)](screenshots/TradeScreen.png) | [![Portfolio screen](screenshots/thumbs/PortfolioScreen.png)](screenshots/PortfolioScreen.png) | [![History screen](screenshots/thumbs/HistoryScreen.png)](screenshots/HistoryScreen.png) |
| **Live market** — price, chart, order book | **Order entry** — market and limit orders | **Performance** — equity, balances, PnL | **Ledger** — every fill, in order |

*Click any screenshot to open the full-size image. Top Up and Withdraw are reached from the
Portfolio header and are not pictured.*

---

## The pitch

Many paper-trading apps are games. They show a candlestick chart, invent a fill, and hand out
confetti. They teach the dopamine of trading without the discipline: no execution risk, no
accounting rigor, no consequences.

**PaperTradingApp takes the opposite approach.** It treats a practice account like a real one.

- Orders only execute against a **fresh live market tick** — never a cached chart or the last
  price before a disconnect.
- Every balance, quantity, price, and PnL figure uses **exact decimal arithmetic**, not floating
  point.
- Every fill lands in an **append-only ledger** that can be audited line by line.
- The portfolio, cost basis, and equity curve **survive process restarts**.
- The app still works when the network does not: cached charts and local history stay visible,
  while trading is explicitly disabled.

The result is a simulator a serious trader can trust — and a shared codebase that can grow into a
real product.

> **One-line thesis:** the trust layer for retail crypto trading education is missing. We are
> building it as a native, live-data practice terminal, starting with Bitcoin.

### At a glance

| Dimension | Detail |
|---|---|
| **Product stage** | Pre-launch: working Android simulator |
| **Accounts** | Single local wallet; no sign-up, cloud sync, or multi-user support yet |
| **Platform** | Android simulator; minimal read-only iOS shell over the shared core |
| **Market** | Retail crypto education, trading practice, and strategy validation |
| **Model** | To validate: consumer subscription, B2B white-label, community layer |
| **Data** | Binance public spot market data — no account, no API key, no authenticated endpoint |
| **Order types** | Market and limit orders |
| **Accounting** | Exact 34-digit decimal math, average-cost basis, realized/unrealized PnL |
| **Reliability** | Offline cache, reconnect backoff, freshness gating, atomic persistence, migrations |
| **Validation** | 281 automated tests; 86.1% line coverage on the shared trading core |
| **License** | Apache 2.0 — open source |

---

## The problem

Crypto trading is an expensive place to learn:

- **Real money is the tuition.** Beginners learn position sizing and risk management by losing
  capital, often in the first few weeks.
- **Existing simulators fake the hard parts.** They use delayed data, unrealistic fills, or no
  fees and slippage at all, so the habit they teach does not transfer.
- **Web-first tools feel like dashboards, not terminals.** Mobile users get shallow chart viewers
  with ads and no portfolio integrity.
- **Trust is the bottleneck.** After repeated exchange failures and opaque fees, "show me exactly
  what happened and why" is the feature users care about most.

PaperTradingApp is built around that last point. A practice account is only useful if the numbers
are real, the fills are explainable, and the record cannot be rewritten.

## The opportunity

Retail crypto trading is global and mobile-first, but the category has a trust deficit. Users need
a credible place to build skill before risking capital, and exchanges, educators, and communities
need a practice layer they can stand behind.

Our wedge is deliberately narrow: **the most liquid crypto asset, a native mobile terminal, and an
execution engine that behaves like the real thing.** From there the product can expand into more
markets, deeper analytics, social competition, and white-label partnerships — without ever
pretending to be a brokerage on day one.

**Why now:**

- Retail market participation is mobile-first, but serious practice tools are still desktop-shaped.
- Trust in centralized platforms is fragile; transparent, local-first software is a differentiator.
- Creator-led finance education needs a credible practice environment it can point its audience to.

---

## Why this is different

### 1. Live market data, with no credentials

The app streams Binance's public **BTCUSDT** kline and aggregate-trade feeds, renders candles over
REST, and shows live order-book depth. No exchange account is required, and no credential ever
enters the app. (The UI labels the pair **BTC/USD** for a clean practice experience; the underlying
public market is BTC/USDT.)

### 2. Execution discipline, not a “buy” button

Trading is enabled only when **all** of these are true at the moment of execution:

- the app is foregrounded,
- the live WebSocket session is connected,
- a valid tick has arrived in that session,
- the tick is at most **10 seconds** old on a monotonic clock,
- the tick still belongs to the current session and is the latest accepted tick,
- the wallet has sufficient funds.

A disconnect, a backgrounding event, or a stale tick immediately disables both sides. Reconnecting
is not enough — a new valid tick is required. This is the behavior real traders need to internalize.

### 3. Accounting you can audit

Money math is not `Double`. All balances, quantities, execution prices, and PnL use
`BigDecimal`-style exact decimals with explicit 34-digit division and truncation rules. Cost basis
is relieved directly, not through a rounded average-entry intermediate. Display rounding never
writes back to state.

Each trade row stores its execution price, BTC quantity, USD amount, source-event time, local
receive time, and commit time. The ledger is append-only, protected by database triggers.

### 4. The moments that break most apps

- **Background limit fills:** an Android foreground service keeps the aggregate-trade stream alive
  so limit orders can fill while the user is elsewhere. It shows a sticky notification with a stop
  action, posts a notification for each fill the user cannot see, and starts streaming again the
  next time the app is opened.
- **Process death:** the wallet, ledger, candles, open orders, and equity history are restored; the
  wallet is never reinitialized over existing data.
- **Offline:** cached candles, balances, and history remain accessible; a global banner explains the
  loss of connectivity; trading is disabled.
- **Rapid interaction:** interval switches cancel obsolete chart requests without killing the
  shared execution-price stream; duplicate order submissions are idempotent by `local_order_id`.

### 5. Native Android UX, shared trading core

The trading rules live in one Kotlin core module. Android renders them with Jetpack Compose; a
minimal SwiftUI shell on iOS observes the same session for read-only price and balances. The UI
dispatches intents and never reimplements business logic. That separation keeps the domain testable
and gives the product a clean path to new features.

---

## What's built

### Product walkthrough

1. **Open the app → Market.** A live BTC/USD price, the 24-hour change, 24-hour high/low and
   BTC/USD volume, six chart intervals (`1m`, `15m`, `1h`, `1d`, `1w`, `1M`), a candlestick chart,
   live order-book depth, and an aggregate-trade tape.
2. **Tap Buy or Sell → Trade.** Choose a market or limit order, enter a USD or BTC amount, or use
   25% / 50% / Max presets. Limit orders derive quantity, price, and total from each other, and the
   modify-order sheet also offers 75%.
3. **Review and execute.** Market orders fill at the captured live tick with zero fees and zero
   slippage (the current model). Limit orders reserve funds and fill when a fresh aggregate trade
   crosses the limit, at the limit price.
4. **Manage open orders.** Modify or cancel individual limit orders, or cancel all of them.
5. **Track the portfolio.** Total value, USD/BTC balances, reserved funds, average entry,
   realized and unrealized PnL, and a year-to-date equity curve derived from the ledger and daily
   closes.
6. **Review history.** A paginated, filterable, append-only trade ledger with timestamps.
7. **Move practice cash.** Simulated top-ups and withdrawals are recorded as idempotent cash-flow
   entries and included when the equity curve rebuilds — no payment rails, no real money.

### Screen map

| Screen | What it answers |
|---|---|
| **Market** | What is the market doing right now, and what does liquidity look like? |
| **Trade** | What exactly will I buy or sell, at what price, and can I afford it? |
| **Portfolio** | What do I own, what is it worth, and how did I get here? |
| **History** | What did I actually do, in chronological order? |

### Feature matrix

| Area | Shipped |
|---|---|
| Market data | Live kline + aggTrade WebSockets, REST candles, 24h stats, partial-book depth snapshots, trade tape |
| Charting | Candlestick chart with scroll/zoom, six intervals, cached fallback |
| Order entry | Market & limit, buy/sell, USD/BTC/total inputs, presets, inline validation |
| Execution | 10-second freshness gate, session identity, idempotent submission, atomic commit |
| Limit orders | Reservation accounting, live cross detection, modify, cancel, cancel all |
| Portfolio | Total value, balances, reserved funds, average entry, realized/unrealized PnL, unrealized PnL % of cost basis |
| Analytics | Year-to-date equity curve, YTD order count, volume, win rate |
| History | Paginated ledger, buy/sell filters, empty states |
| Cash management | Simulated USD top-up and withdrawal with idempotency keys |
| Reliability | Offline banner, stale-price states, reconnect backoff, restart recovery |
| Platform | Android Compose app (full simulator); read-only iOS shell |
| Background | Android foreground service for live trade streaming and limit fills |

---

## Under the hood

### Design principles

1. **The UI never decides a fill.** Screens dispatch intents; a single application-scoped session
   store owns state and mutations.
2. **Market data is untrusted input.** Responses are validated for structure, OHLC coherence,
   timestamp ordering, and duplicate/conflicting candles before touching state or cache.
3. **No fresh price, no trade.** Cached charts and stale ticks are for display only.
4. **Money is exact.** No binary floating point determines balances or order validity.
5. **Commits are atomic and idempotent.** Wallet updates and ledger rows land together, guarded by
   a revision check and a unique order identifier.
6. **Failures are explicit.** Loading, empty, offline, stale, and recoverable-error states are
   modeled rather than hidden.

### Architecture

```mermaid
flowchart TB
    subgraph Feeds["Binance public market data · no credentials"]
        K[Kline WebSocket]
        T[Aggregate-trade WebSocket]
        D[Depth partial-book WebSocket]
        R[REST candles · 24h stats]
    end

    subgraph Core["Kotlin core module"]
        V[Validation and mapping]
        S[TradingSessionStore<br/>MVI state · freshness · reconnect]
        X[OrderExecutor + LimitOrderManager]
        A[Exact decimal accounting]
        P[Repositories]
    end

    DB[(SQLDelight<br/>wallet · ledger · candles · orders · equity)]
    AND[Android Compose UI]

    R --> V
    K --> V
    D --> S
    T --> X
    V --> S
    S --> X
    X --> A
    A --> P
    P --> DB
    S --> AND
```

### Layer boundaries

| Layer | Responsibility | May depend on |
|---|---|---|
| `domain` | Models, exact decimal math, trading rules, ports | Kotlin stdlib, kotlinx-datetime, bignum |
| `data` | Binance clients, SQLDelight stores, repositories | `domain` |
| `session` | Session store, order executor, limit-order manager, freshness | `domain`, `data` via ports |
| `app` | Android Compose UI, Koin wiring, foreground service | `session`, `domain.model` |

Compile-time module splits and package rules keep trading logic out of the UI. No Compose,
Android SDK, Ktor, or SQLDelight types leak into `domain`.

### Persistence model

```text
wallet          single row, revision-checked, exact-decimal balances + reservations
trade           append-only ledger, unique local_order_id, source/receive/commit timestamps
limit_order     open/filled/cancelled with reserved funds and cost basis
candle          validated OHLCV cache, bounded per symbol/interval
cash_flow       deposits, withdrawals, series-start baseline, idempotency keys
equity_point    daily equity derived from ledger + cash flows + daily closes
```

Migrations are versioned (`.sqm`) and verified in tests. All financial values are stored as
canonical decimal strings via SQLDelight column adapters; timestamps are epoch milliseconds.

### Telemetry

Firebase Analytics and Crashlytics are wired through the Google services Gradle plugin. The project
config lives at `app/google-services.json` and its `package_name` must stay `org.trading.project`,
the `applicationId`; the plugin fails the build when the file is missing or the package does not
match. Dependency versions are pinned by the Firebase BoM in `gradle/libs.versions.toml`; the
Crashlytics Gradle plugin is versioned separately there.

The dependencies are declared on `androidMain` only, so `sharedLogic` keeps no Firebase or Play
Services types and the trading engine stays testable without them. Analytics records automatic app
usage events (sessions, screens, app updates); Crashlytics records uncaught exceptions with the
stack trace, app version, and device metadata. Orders, wallet balances, PnL, ledger rows, and any
other financial value are never attached to an event, custom key, log line, or crash report. Debug
and release builds both collect — see [Safety and trust](#safety-and-trust).

Release stack traces are obfuscated by R8, so the plugin uploads `mapping.txt` with
`uploadCrashlyticsMappingFileRelease`; `app/proguard-rules.pro` keeps `SourceFile` and
`LineNumberTable` so reports decode to file and line. Verify the upload task is registered with
`./gradlew :app:tasks --all | grep Crashlytics`. To exercise the pipeline, enable Crashlytics for
the Android app in the Firebase console (project `papertradingapp-860a9`), trigger a crash on a
debug build, and wait a few minutes for the report.

Adding a new Firebase product: add its module without a version next to `firebase-analytics` in
`gradle/libs.versions.toml` and declare it on `androidMain` in `app/build.gradle.kts`.

---

## Engineering quality

- **281 automated tests** across the shared core, Android host integration suites, and Android app
  (the two iOS driver tests run only on macOS/Xcode).
- **Integration suites run the real SQLDelight schema** against a JVM SQLite driver, real stores,
  repositories, executor, limit-order manager, and session; only network feeds, the clock, and
  foreground signals are test doubles.
- **86.1% line coverage** on `sharedLogic` (12.1% on `app`, 44.1% merged) — no coverage gate yet.
- **Deterministic accounting tests** for 34-digit division, Max-sell dust, direct cost-basis
  relief, stale-price valuation, idempotent retries, and restored order identifiers.
- **Market-data contract tests** for malformed payloads, conflicting duplicates, sequence gaps,
  ordering, reconnects, and stale ticks.
- **Migration tests** that upgrade older databases without losing wallet, ledger, or candle data.
- **Static analysis and reports:** detekt, Android Lint, and Kover are wired as report-only tasks.

Run the full verification set:

```bash
./gradlew :sharedLogic:testAndroidHostTest
./gradlew :app:testDebugUnitTest
```

---

## Safety and trust

This project is deliberately constrained:

- **No real orders.** No order-submission endpoint is implemented.
- **No credentials.** No API keys, secrets, or authenticated Binance endpoints.
- **No real money.** Top-ups and withdrawals are local simulation entries.
- **No hidden valuation.** Portfolio valuation is marked stale when it is not based on a live
  price, and trading is disabled in that state.
- **No trading data leaves the app.** Firebase Analytics records automatic app usage events and
  Crashlytics records crash stack traces only; orders, balances, PnL, and ledger rows stay in the
  local database and are never attached to an event, log line, or report.
- **No silent corruption.** Failed writes do not claim success; wallet mutations and ledger rows
  commit atomically.

PaperTradingApp is a simulator, not a brokerage, and is not financial advice.

---

## Run it

### Prerequisites

- JDK 17 or newer (Android Studio's bundled JDK works)
- Android SDK 37
- Android device or emulator

### Android

```bash
# Build
./gradlew :app:assembleDebug

# Build and install on a connected device/emulator
./gradlew :app:installDebug

# Unit tests
./gradlew :app:testDebugUnitTest
```

On Windows, use `gradlew.bat` instead of `./gradlew`.

### iOS

The SwiftUI shell is read-only and requires macOS with Xcode. Open `iosApp/iosApp.xcodeproj`, or
compile the shared framework from Gradle on any host:

```bash
./gradlew :sharedLogic:compileKotlinIosSimulatorArm64
```

Trading and the full terminal are Android-only today.

### Quality reports (report-only)

```bash
./gradlew detekt
./gradlew :app:lintDebug
./gradlew koverHtmlReport

# Compose compiler stability diagnostics (opt-in)
./gradlew :app:compileDebugKotlinAndroid -PcomposeReports=true
```

Reports land in:

- detekt: `<module>/build/reports/detekt/`
- Android Lint: `app/build/reports/lint-results-debug.*`
- Compose stability: `app/build/reports/compose/` (reports) and
  `app/build/metrics/compose/` (metrics)
- Kover HTML: `sharedLogic/build/reports/kover/html/index.html`,
  `app/build/reports/kover/html/index.html`, merged in `build/reports/kover/html/index.html`
- Kover XML: `sharedLogic/build/reports/kover/report.xml`,
  `app/build/reports/kover/report.xml`, merged in `build/reports/kover/report.xml`

The merged Kover report excludes generated SQLDelight classes.

---

## Project layout

```text
PaperTradingApp/
├── sharedLogic/
│   └── src/
│       ├── commonMain/        Domain, data, session, SQLDelight schema and migrations
│       ├── androidMain/       Android drivers: database, networking, clock, connectivity
│       ├── commonTest/        Deterministic business, math, and market-data tests
│       └── androidHostTest/   Real-database integration suites
├── app/
│   ├── google-services.json   Firebase client config (package org.trading.project)
│   └── src/androidMain/       Compose screens, theme, Koin wiring, foreground service
├── iosApp/                    SwiftUI shell over the shared session (read-only)
├── screenshots/               App screenshots used in this README
├── openspec/                  Product and engineering specifications
└── gradle/libs.versions.toml  Central dependency and plugin versions
```

Key entry points:

- `sharedLogic/.../session/TradingSessionStore.kt` — application state and intent handling
- `sharedLogic/.../session/OrderExecutor.kt` — market-order execution gate
- `sharedLogic/.../session/LimitOrderManager.kt` — reservation, matching, cancel/modify
- `sharedLogic/.../domain/math/` — exact decimal accounting and PnL
- `sharedLogic/.../data/persistence/` — atomic SQLDelight stores
- `app/.../ui/` — the Compose terminal screens

---

## Roadmap

| Horizon | Focus |
|---|---|
| **Now** | Android simulator feature-complete for the current scope: live data, market & limit orders, portfolio analytics, ledger, offline resilience, background fills |
| **Next** | More trading pairs; configurable fees, slippage, and spread; onboarding and guided practice; deeper performance analytics |
| **Later** | Accounts and cloud sync; strategy replay and backtesting; leaderboards and social challenges; price alerts and widgets; Google Play launch |

### Business-model hypotheses

These are directions to validate, not current revenue:

1. **Consumer subscription** — advanced analytics, backtesting, unlimited history, and ad-free
   practice.
2. **B2B / white-label** — a licensed simulation core for exchanges, educators, and trading
   communities that want a credible practice environment.
3. **Community and creator layer** — opt-in leaderboards, shared strategies, and challenges that
   drive retention and acquisition.

The broader thesis: as retail crypto participation grows, trust and education become the
differentiators. A simulator that can prove its fills, accounting, and risk controls is a credible
on-ramp to whatever comes next — without pretending to be a brokerage on day one.

---

## Documentation

- `openspec/project.md` — product decisions, conventions, and verification rules
- `openspec/changes/live-data-paper-trading/` — the core simulator design and specs
- `openspec/changes/add-portfolio-equity-chart/` — equity history design
- `openspec/changes/connectivity-offline-banner/` — offline behavior

---

<div align="center">

**Built with Kotlin · Android · Apache License 2.0**

*Practice like it's real. Keep the risk at zero.*

</div>
