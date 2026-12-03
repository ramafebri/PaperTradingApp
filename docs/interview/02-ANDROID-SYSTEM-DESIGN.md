# 02 — Android System Design

Design questions reward requirements first. Never draw boxes before you say what the system must
guarantee.

The opening move, every time:

> "Before I design, three questions: what is the freshness guarantee, what must survive process death,
> and what is allowed to be best-effort?"

---

## Q1. "Design the background fill system from scratch."

**Clarify**
- Fill while the app is closed, or only while open?
- How late is acceptable — one second or one minute?
- Survive a reboot, or just process death?
- Is a backend allowed?

**Frame**
> "A fill is money: a correctness problem before a background-execution problem. Never double-fill,
> never fill on stale data, be honest when it cannot run."

**Answer**
> "Four owners, one each: a **feed** producing ticks, a **matcher** turning a tick into at most one fill
> per order, a **store** committing wallet and ledger atomically, a **notifier**. One writer is the
> point: two matchers is how you get double fills, and no database idempotency fixes that."

| Requirement | Mechanism |
|---|---|
| No fill on stale data | Only current-session ticks; anything older than the 10-second freshness window is ignored |
| No double fill | One matcher, one mutex on order mutations, fill written in the transaction that closes the order |
| Survives process death | Orders and fills are rows, not memory; the service restarts and re-reads open orders |
| User can see it | One notification per fill, stable IDs, an in-app paused state |
| Honest failure | A paused state with a reason, never a silent stop |

Lifecycle: start from a visible activity (Android 12+ forbids a background start), promote with the
right type, stream idempotently, stop cleanly when the OS withdraws permission or the daily cap hits.

Copy: single-writer matcher, idempotent `start()`, start gate, atomic commit. Change: the service type
needs a policy answer; "paused" must be first-class UI.

**Trade-off:** client-side matching means zero backend and instant shipping, but no promised fill while
the app is dead. Server-side inverts both. For paper trading, client for v1 with the limitation written
into the product.

---

## Q2. "The trading session is one app-scoped singleton. Where does that break on Android?"

**Answer**
> "The right owner for money — money must outlive screens. Four sharp edges on Android."

- **Process death.** Memory gone, database left. Fine: the ledger is the truth. Store-only UI state (a
  typed amount, a sheet's tab) does not return; `rememberSaveable` covers the tab and the two sheet
  flags, not the form.
- **Lifecycle ownership.** The scope is inline with a `SupervisorJob`, never cancelled — right for app
  scope, but nothing is structured under a screen, so per-screen effects must be cancelled by the
  composition.
- **Doze and OEM killers.** App scope is not background permission; a running store does not keep the
  socket alive.
- **Multiple processes.** A `companion object` gate is process-global and easy to test, but two
  processes would fight. Single-process today; keep it explicit.

Add: `close()`/`stop()` for tests and a logout path, and one small interface per responsibility.

---

## Q3. "Add accounts and cloud sync without turning this into a networked trading app."

**Clarify**
- Identity, cross-device history, or social features?
- Does the server ever author a trade?
- Two devices trading the same wallet offline?

**Answer**
> "Local stays the source of truth for execution; the server replicates and holds identity. No order
> leaves the device, and the ledger becomes portable."

1. **Identity** outside the trading core: sign-in returns an account ID; store per account, database
   namespaced by it.
2. **Operation log, not state sync.** Each ledger row gets a client-generated ULID and idempotency key.
   Sync appends rows, never "balance = X".
3. **Conflict rule:** the server rejects an operation that would drive a balance negative given its
   rows. An offline device replays its own rows and receives the rest; an impossible result marks the
   wallet "needs reconciliation" and disables trading — history is never rewritten.
4. **Never syncs:** API keys (there are none), exchange credentials, telemetry with amounts.

**Trade-off:** concurrent trading needs a server-side matcher or a wallet lease. Ship
single-writer-per-account (last sync wins the lease); two-device trading is out of scope for v1.

---

## Q4. "A price widget and a Wear tile. Where does the shared code stop?"

**Answer**
> "A widget cannot own a socket. It is a read-only view over state someone else produced."

- The session persists the last price snapshot and timestamp while it runs.
- The widget renders it with an "as of" marker when stale, never as live — the rule that governs
  execution.
- Refresh: WorkManager at a coarse interval, or push with a backend. A widget polling a WebSocket is a
  battery complaint.
- Wear: same shared state, read-only, no order entry. Trading on a 40 mm screen with no confirmation is
  a product risk I would refuse.

**Shared code stops** at the state boundary: `AppUiState` and formatting are shared; `Glance` and Wear
Compose are platform UI. No business rule moves into either.

---

## Q5. "How do you keep the boundary between `sharedLogic` and `app` real?"

**Answer**
> "Modules first, conventions second, tests third."

- `sharedLogic` cannot see Compose — it is not on its classpath. `app` sees only `session` and
  `domain.model`.
- No platform type in a `commonMain` signature. Platform-shaped things go behind a `domain/port/` port
  — clock, connectivity, database driver, networking engine — bound in Koin on Android and in the iOS
  adapter.
- The cost is visible: with no Compose in `sharedLogic`, `app/compose-stability.conf` must *promise*
  which model types are immutable. Name that promise as a boundary cost.

A port per dependency is over-engineering until the second platform. The iOS shell is the evidence the
seam was needed.

---

## Q6. "Four engineers, six weeks, eight requests. What ships?"

Requests: more pairs, fees and slippage, cloud sync, leaderboards, iOS trading, backtesting, alerts,
white-label.

**Answer structure**
> "Optimise the one number that decides whether the product exists: retained users who place a fifth
> trade. That rules out breadth."

- **Ship:** Play launch readiness (policy, crashes, startup); onboarding to first trade; fees and
  slippage as a configurable model — the product claims realism and their absence is the biggest
  credibility gap.
- **Defer:** cloud sync, leaderboards, backtesting — all need accounts or history depth.
- **Say no:** iOS trading, white-label — second-product bets that teach nothing about retention.

**Why fees before pairs:** a second asset multiplies data, validation and UI for the same user; fee
realism decides whether practice transfers, which is the thesis. It is small: one domain rule plus
display, covered by existing accounting tests.

**Metric:** install-to-first-trade time, fifth-trade rate at week two.

---

## Q7. "Design the market-data boundary for untrusted input."

**Answer**
> "Treat Binance as hostile. Every field is a claim until validated."

1. **Transport:** schema-versioned parsing, unknown fields ignored, malformed frames dropped
   individually — one bad frame must not kill the socket.
2. **Semantics:** positive prices and quantities, timestamps in a sane window, candle opens aligned to
   the interval, weekly opens Monday 00:00 UTC, monthly on month start, no gaps shown as data.
3. **Ordering:** drop out-of-order candles and older trades. A reconnect gives a new session ID, and
   only a tick with the current one can authorize anything.
4. **Failure:** reconnect with backoff, cached candles stay visible, the quote is marked stale, trading
   is disabled. A stale price shows "as of" and never reaches the executor.

**Say it out loud:** "fresh" is not "recently received" — it is "current session, inside the 10-second
freshness window, monotonic clock". Wall-clock time cannot prove freshness; a device can change its
clock.
