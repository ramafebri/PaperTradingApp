# 07 — Correctness and Money

For a trading product, this decides whether they trust you with the domain. Answer with invariants and
failure modes, not API names.

---

## Q1. "Walk me through a $500 market buy, from tap to ledger."

**Answer**
> "The tap dispatches an intent. The store validates it, freezes one price snapshot, builds a wallet
> transition, and commits wallet and ledger row in one transaction. Nothing leaves the device."

1. **Intent.** `SubmitOrder` with a USD amount parsed to `Decimal`; `canSubmitOrder` is derived in
   state — fresh quote, valid amount, sufficient balance.
2. **Capture.** `ExecutionEligibility.capture()` returns a snapshot only if foregrounded, the session
   ID matches live, the tick is inside 10 seconds on a monotonic clock, and no newer tick landed, so
   the validated price is the fill price.
3. **Transition.** `WalletTransition.create(wallet, request, snapshot, now)` computes quantity via
   `divide34`, returning the new wallet and ledger entry, mutating nothing.
4. **Commit.** `walletStore.commit(transition)` writes both in one SQLDelight transaction: balance and
   ledger row, both or neither.
5. **Projection.** The store re-derives `AppUiState`: balances, reserved, average entry, realized and
   unrealized PnL, equity.

`OrderExecutor` serialises submissions, so two fast taps cannot both pass the balance check; the mutex
is the seatbelt, the transaction the airbag.

---

## Q2. "How do you know the ledger is right?"

**Answer**
> "By invariants I can assert in tests and at runtime, not by reading it."

- `available + reserved = total` for USD and BTC.
- The wallet equals the ledger sum (buys, sells, cash flows) from empty.
- No negative balance; no reservation above total.
- Cost basis matches remaining BTC under prorata relief.
- Equity rebuilt from the ledger equals the stored series.

If they disagree, the ledger wins: the wallet is a rebuildable projection, the ledger is append-only.
Each row records what changed, why, price, order ID and timestamp; nothing derives from an earlier
row's rounding.

---

## Q3. "Why exact decimals, and where does rounding live?"

**Answer**
> "The product promises real numbers. Floating point loses a cent after enough trades and the ledger
> stops reconciling."

- Canonical plain strings via a `Decimal` adapter; never `REAL`, `NUMERIC`, or SQL arithmetic.
- `divide34`: 34 significant digits, `TOWARDS_ZERO`.
- Rounded once, at display, via `roundedForDisplay` / `TradeMath.displayUsd`.
- Relief is direct prorata allocation, not an average-entry intermediate: average entry is display
  only, and using it is where cents drift.
- Max-sell is the largest whole-cent amount within the live balance and may leave dust. Deliberate.

`TOWARDS_ZERO` never rounds a quantity above what the user owns; the safe direction cannot create
value.

---

## Q4. "A user says their balance is off by one cent. First 30 minutes?"

**Answer**
> "First: is the stored wallet wrong, or the display? Different bugs, different severity."

1. Reproduce the trade sequence in a host test against the real schema.
2. Compare wallet row with ledger sum.
3. Match: formatting, or a derived value (average entry, unrealized PnL).
4. Differ: bisect the ledger — replay, find the first row that breaks an invariant.
5. Check the release for a migration or changed rounding path.
6. Suspects: prorata vs average entry, a fee folded into price, a `Double` at a boundary.

Patch nothing; repair is a replay from the ledger, logged as a non-financial count.

---

## Q5. "Why can't a cached price authorize an order?"

**Answer**
> "The failure is silent: the user taps a visible price and fills at one the market left minutes ago."

- Foregrounded; background fills are matched by the limit engine, not authorised by a tap.
- Session ID matches live; a reconnect is a new session, so old ticks are not fresh.
- Under 10 seconds on a **monotonic** clock — wall time can be changed, NTP can jump.
- The snapshot is still the latest, so a tick between validation and execution invalidates the capture.

`displayQuote` keeps the last price for valuation, marked "as of"; `livePrice` is the only price
execution reads. Two fields, two contracts.

---

## Q6. "Add fees and slippage without breaking PnL."

**Answer**
> "Model them at execution time, store them, never recompute from config."

- **Fee:** its own ledger amount, never folded into price; raises cost basis on a buy, reduces proceeds
  on a sell, and the PnL formula is unchanged.
- **Slippage:** store `quotedPrice` and `executedPrice`; deriving executed at read time lets a settings
  change rewrite history.
- **Policy:** resolved at submission, snapshotted onto the trade row.
- **Backfill:** zero, explicitly, in a migration. Never rewrite old fills.
- **Tests:** wallet equals ledger sum; buy-then-sell at one price loses exactly the fees.

A fee is a ledger row, not a rounding detail; invisible in history, the product lies about its costs.

---

## Q7. "Partial fills — how would you add them?"

**Answer**
> "A state machine with a filled quantity; the reservation releases pro rata."

- Each fill is a ledger row keyed by order ID and trade ID, so replay cannot double-count.
- Remaining reservation = original − filled, in `Decimal`.
- Closes at `filledQuantity == quantity`; until then it stays matchable.
- Deduplicate by **trade ID** — reconnects replay ticks; safer than price and time.
- Partial fills must be visible, or the user cannot tell the order is working.

Today a fill closes the order, so idempotency is structural; partial fills make the trade ID
load-bearing.

---

## Q8. "Atomicity and concurrency — where can this break?"

**Answer**
> "Three places: two writers, a half-written mutation, a retry."

- **Two writers:** `OrderExecutor` and `LimitOrderManager` mutexes plus one commit; a market order and
  a limit fill racing on one balance serialise, the second re-reading the wallet.
- **Half-written:** impossible while wallet and ledger commit together; every money path goes through
  `commit`.
- **Retry:** a retried fill must find the order closed. Structural, not a flag.

One global mutex would serialise unrelated work and queue a chart read behind a fill; lock the
smallest consistent thing.

---

## Q9. "Migrations. What is the risk?"

**Answer**
> "A wrong migration is silent corruption, and the user cannot tell you what happened."

- New numbered `.sqm`; never edit an old one.
- `verifyMigrations = true` with snapshots, so a mismatch fails the build.
- Transformations get a migration test: old schema, representative rows, new invariants.
- Decimal columns stay canonical strings; reformatting is a money bug.
- Timestamps stay UTC epoch millis.

`allowBackup` restores a database across schema versions — an untested path. Exclude it from backup.

---

## Q10. "What does your test suite not cover?"

**Answer**
> "The parts needing a real device, and the parts needing a real network."

Covered: domain rules (`commonTest`); persistence on the real SQLite schema with only network, clock
and foreground faked (`androidHostTest`); chart geometry as pure functions; service gating under
Robolectric; the Koin graph.

Not covered: iOS runtime, OEM background killing, reconnect storms against live Binance, Compose UI
interaction, screenshots.

86.1% of the shared core counts because the money rules live there; the gap is platform behaviour no
unit test can prove.
