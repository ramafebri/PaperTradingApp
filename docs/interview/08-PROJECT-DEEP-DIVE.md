# 08 — Project Deep Dive

Have a 60-second version, a 5-minute version, and three root-cause stories. Do not narrate the feature
list.

---

## Q1. "Tell me about this project."

**The 60-second version**

> "A Bitcoin paper-trading terminal for Android. Most practice apps are games: invented fills, delayed
> prices, no accounting. This one fills only against a fresh live tick, uses 34-digit decimals, and
> writes every fill to an append-only ledger that survives restarts. Public Binance data: no account,
> no API key, no real order. The engine is Kotlin Multiplatform, so the same rules run on iOS, today a
> read-only shell. The app can be wrong in a way the user cannot detect, so execution, accounting and
> persistence are built around not lying."

Then stop.

---

## Q2. "Why Kotlin Multiplatform? Wasn't that premature?"

**Answer**
> "A bet I would make again, though it has not paid off yet."

For: identical domain, accounting and market-data rules; duplicating money rules in Swift is how two
platforms disagree about a balance. iOS observes the same store for price and balances, zero business
logic in Swift.

Against: iOS has no trading UI, so one real consumer; every platform dependency needs a port; Compose
cannot see shared models, hence the stability config.

**Verdict:** correct architecture, early timing. Had the product died, the KMP work was wasted; it was
defensible because the accounting rules are the asset, not the screens.

---

## Q3. "Why no backend, no accounts?"

**Answer**
> "Nothing about your money leaves the device, and a backend is the slowest way to test whether people
> keep practising."

Consequences: one wallet per device, no cross-device history, no social features, background matching
limited by Android policy — all fixable. A backend before retention evidence is infrastructure for
users who do not exist.

Revenue: licence the simulation core to exchanges, educators and communities; subscription after
retention.

---

## Q4. "Why Binance public data? What if it disappears?"

**Answer**
> "The most liquid public feed with the two streams this needs: aggregate trades for matching, klines
> for the chart. No credentials, so no secret to leak and no account to be banned."

Risks: single vendor, geo-restrictions, terms of use, schema drift, and `BTCUSDT` is not `USD`; the UI
says USD by decision, a simplification a real product would price honestly.

Mitigation: ports, defensive parsing, malformed frames dropped, out-of-order candles ignored, reconnect
producing a new session ID so old ticks cannot authorize a trade; swapping vendor is a data-layer
change.

---

## Q5. "What is the biggest risk to this product?"

**Answer**
> "That realism is not what people want. A gamified app with confetti may retain better than an honest
> terminal."

Cheap test: fees and realistic fills versus a frictionless version, then who returns for a fifth
trade. If gamification wins, the thesis is wrong.

Second risk: distribution — no accounts, no growth loop.

---

## Q6. "You have 30 days to launch. What do you cut?"

**Answer**
> "Cut breadth, keep trust."

Keep: one interval, market and limit orders, portfolio and ledger, offline and stale states, the fill
notification, Play readiness.

Cut: five chart intervals (keep 1m and 1h), order book, trade tape, iOS, background matching — biggest
policy risk, smallest retention bet. Explaining a rejected foreground service is worse than none, and
an interval is a selector, not a differentiator.

---

## Q7. "Where does this break at 10x?"

**Answer**
> "At 10x the first break is not performance: there is no way to support anyone."

- **Support:** one local wallet, no account, no server-side record; lose the phone, lose the history.
- **Data:** every user pulls the full candle history; no shared cache.
- **Vendor:** one WebSocket, one REST host, no failover.
- **Policy:** 10x users means 10x the Play scrutiny.
- **Product:** one asset and one order type is not a moat.

First fix: accounts and a server-side ledger replica, for support and portability, not execution.

---

## Q8. "What decision would you reverse?"

Pick one. Three candidates:

> "I would not have added the iOS shell before there was a user. It proved the seam but added a
> platform to maintain before the loop was validated: Android first, seam second, iOS when a user
> asked."

or

> "Navigation is a hand-rolled enum with `rememberSaveable`. Fine for four tabs, but no back stack —
> system back exits from any tab — and no deep links. I declared `navigation3` and never used it,
> worse than not declaring it."

or

> "Zero fees and zero slippage. It simplified the engine and undercuts the claim that practice
> transfers."

Choose the one you can defend without excuses.

---

## Q9. "Tell me about the hardest bug."

Use the equity chart: counterintuitive cause, verifiable fix.

> "The equity chart rendered nothing for one large-balance account — no line, grid, labels or empty
> state. The data was fine. Vico's `Size.Auto` takes its widest label's width unclamped; once that
> reached the chart width, `chart.layerBounds` was empty and `CartesianChartHost` returned before
> drawing.
>
> The fix: compact tick formatting above a million and scientific beyond trillions, plus a cap on the
> end axis width. Then a formatter test, because the bug was formatting, not drawing."

The symptom pointed at data; the cause was layout. Charts fail silently, so debug by eliminating
layers.

**Second story:** the candle y-axis collapsed to one label because Vico's step comes from price
magnitude, not the visible range; fixed by publishing a fitted price scale in the extras and placing
ticks by step.

---

## Q10. "The 500-line rule. Did it help or hurt?"

**Answer**
> "It helped, and it cost a week."

It split `TradingSessionStore` into a state holder plus controllers: routing, ticket, orders, wallet,
chart, live feed, signals, background streaming. Each concern is testable and features have an obvious
home. Cost: indirection, three files per flow, and tests split into fixtures plus seven per-area
classes.

A line limit is a proxy for a responsibility limit; the number is arbitrary, the decomposition was
not. I would split by responsibility and let the count follow.

---

## Q11. "What are you proudest of, and what did you get wrong?"

**Proudest:** the execution gate and atomic ledger. "A fill cannot happen on a stale price, and a
balance cannot change without its ledger row. Neither shows in a demo; both are why it can be
trusted."

**Got wrong:** root-level `collectAsState`, first-frame permission request, `allowBackup`; and I built
the iOS shell before validating the Android app.

---

## Q12. "How would you validate this with real users?"

**Answer**
> "Not with downloads. The share of new users who place a fifth trade in week two."

Recruit ten trading-education communities, watch five first sessions, instrument open → first trade →
fifth. A drop at the ticket is trust or complexity; after the first trade it is the loop.

If a frictionless, gamified version retains better, the thesis is wrong — learn it in a month, not a
year.
