# 01 — Case Studies

Five formats, answered end to end. Clarifying questions first: they are graded as heavily as the
solution and they buy thinking time.

Every case: **Clarify**, **Frame**, **Answer**, **Week one**, **Metric**, **Risk**, **What I'd decline**.

---

## Case 1 — "The chart stutters on a mid-range phone. Fix it."

**Clarify**
- Device, Android version, aggressive OEM power saving?
- Pan, zoom, or live tick?
- JankStats, trace, or user report? Debug or release?
- Interval and candle count?

**Frame**
> "Frame time above 16 ms panning 1,000 candles at initial zoom, mid-tier device, release build.
> Target p90 under 16 ms, not a prettier chart."

**Answer**
Composition, layout, or drawing — three causes, three fixes.

> "Ten-second Perfetto trace of a pan on the worst device, JankStats for the jank rate, a
> macrobenchmark for before/after. Then attribute the frame."

Already done:
- The whole series is the model; the viewport is not data. Per-viewport slicing stepped whole candles
  and rebuilt both panes on every pointer event.
- `ChartSeries`, the decimal-to-`Double` conversion and both Vico layer partials are built off-main in
  `rememberChartPreparation`, keyed on candles and interval; a newer request cancels the older, so the
  payload matches the selected interval.
- Panning changes only the `ExtraStore` (y-fit), published as an **8-candle bucket** by
  `ChartWindowPublisher`. Vico recomputes ranges only on model or extras change, so the axis rescales
  per bucket, not per pixel.
- Both panes share one `VicoScrollState`, one `VicoZoomState`, and `ChartStyle`'s width, spacing and
  axis width.
- The default interpolator is remembered: a new instance per composition is part of the layer's
  `remember` key, so forgetting it rebuilds the chart every recomposition.

Next: per-item work in composition (formatting, strings, allocation), recompositions from root state,
draw calls in the candle layer, the volume pane rescaling per publish instead of per bucket.

**Week one:** baseline, fix the biggest contributor, re-measure; a second fix only if the number moved.

**Metric:** p90 pan frame time, jank rate per session, same on the R8 release build.

**Risk:** optimising on a fast device or in debug — fake wins.

**Decline:** a raw Canvas rewrite — a quarter of work to beat a library that is 30% of the frame.

Recomposition is proved with Layout Inspector counts, `Composer.changed` vs `changedInstance`, and
commenting out a subtree then re-tracing. Traces say *where*; the experiment says *why*.

---

## Case 2 — "Limit orders stop filling after a few hours in the background."

**Clarify**
- Android versions and OEMs? Swiped away from recents?
- Notification still visible when it stops?
- Resumes on reopen? Orders still open?
- Fill missed, or just not shown — is the trade in the ledger?

**Frame**
> "Background matching is best-effort on Android, not a guarantee. Make the boundary explicit and lose
> as little as the OS allows."

**Answer**
Chain: service → socket → matching → fill persisted → notification. Each link fails differently.

> "It is a `dataSync` foreground service. Android 15 caps that type at six hours a day; I handle
> `onTimeout` by stopping cleanly, because the alternative is the OS killing the process. After the
> cap, matching stops by design. Below 15: the OEM battery manager, Doze, or a swipe-away with
> `START_STICKY` not allowed to restart an FGS from the background."

Already handled:
- Started in `MainActivity.onStart`, never `Application.onCreate`: Android 12+ forbids a background
  FGS start.
- `ServiceStartGate`: idempotent start, a user stop remembered until the next open, failed starts
  recorded so the UI can be honest.
- `store.start()` is idempotent: a process restart with no UI resumes streaming.
- The database is the truth; a matched fill commits atomically, so a dead UI loses nothing.

| Option | Cost | What it buys |
|---|---|---|
| Keep `dataSync`, accept the cap | Matching stops after 6h/day | Zero backend, ships now |
| `specialUse` FGS type | Play review, written justification | A more honest type, same limits |
| Server-side matching + push | Backend, accounts, trust story | Fills that survive device death |
| Foreground-only matching | Product scope shrinks | Truthful, simple, no policy risk |

**Recommendation:** keep the client engine, make the stop explicit — notification and in-app state
saying matching paused, with the reason. Confirm with Play that `dataSync` covers a live matching
stream. Only server-side matching can promise fills while the app is closed.

**Week one:** reproduce on that OS, add the paused state and its copy, emit a diagnostic event (no
financial values) on stop and why.

**Metric:** OS-stopped background sessions; median delay from crossing trade to notification.

**Risk:** Play policy rejection at launch — a blocker, checked before polish.

WorkManager is wrong, not cheaper: 15-minute floor, no socket, cannot catch a trade that crosses for
eight seconds.

---

## Case 3 — "Users say their balance or open orders vanished after an update."

**Clarify**
- Which version pair? A migration in that release?
- One user or a cohort? New device, restore, same device?
- Ledger intact with a wrong projection, or both gone?
- Startup error, or silently empty?

**Frame**
> "Silent data loss is the worst outcome; a loud, recoverable failure is acceptable. First find which
> layer lied: migration, transaction, or UI projection."

**Answer**
> "The ledger is append-only and is the truth; the wallet is a projection that can be rebuilt.
> Mutations and their ledger rows commit in one transaction, so a death mid-order rolls back — no
> debit without its row. A zero balance means the rows are gone, or the projection is wrong."

Order:
1. Compare the database schema version with the app's.
2. Look for a migration exception — build-time verification misses a database restored from a newer
   app.
3. Replay the ledger, compare with the wallet row.
4. Check whether `allowBackup` restored an old database onto a new install.

Repo risk: `android:allowBackup="true"` covers the wallet database. A restore across schema versions,
or onto a device traded since, corrupts. Set it false or exclude the database via backup rules.

**Week one:** backup off, startup reconciliation (wallet vs ledger, repairs the projection), migration
test opening an old schema with data.

**Metric:** reconciliation mismatches per install (zero), startup failures per version.

**Risk:** repair code hiding a real accounting bug. Log a non-financial count; never rewrite ledger
history.

If the ledger is truly gone, say so — a silent reset is worse than admitting corruption.

---

## Case 4 — "Ship a real iOS client in one quarter."

**Clarify**
- Team size, iOS experience? Trading on day one?
- Shared Compose UI, or native SwiftUI?
- Which App Store constraint — background execution or review time?

**Frame**
> "The engine is shared and platform-free. The risk is the UI, plus the two things Android gives us
> free: the database driver and background matching."

**Answer**
> "The seam exists: `sharedLogic` owns domain, data and session and talks out through ports — clock,
> connectivity, database driver, networking engine. The iOS app observes the same
> `TradingSessionStore` for price and balances and dispatches no intents. The quarter is the second
> presentation plus the platform gaps."

1. **Weeks 1–2:** iOS drivers — SQLDelight driver, Ktor Darwin engine, monotonic clock, connectivity,
   one simulator integration test.
2. **Weeks 3–6:** SwiftUI trading UI — market, ticket, portfolio, history — same intents, no new rules.
3. **Weeks 7–10:** parity: offline, stale quote, reconnect, resume.
4. **Weeks 11–12:** polish, TestFlight, review.

**Background matching does not port:** no long-lived FGS for a socket, and `BGTaskScheduler` is
opportunistic. So iOS matching is foreground-only or server-side — a product decision.

**Metric:** shared accounting suite passing on iOS; invariant parity (available + reserved = totals,
ledger reconciles).

**Risk:** deciding the UI strategy late. SwiftUI over KMP is lower risk for a small team; Compose MP
wins only with a Kotlin-only team and a design that accepts Material.

**Decline:** a Compose Multiplatform rewrite in the same quarter *and* a backend.

---

## Case 5 — "Cold start is slow and crash-free is 97%."

**Clarify**
- Slow by which measure — first frame or usable?
- Device mix; cold start after install or after idle?
- Crash-free users or sessions? Mapping uploaded?
- Top crash signature by volume?

**Frame**
> "Startup is a conversion problem, crashes are a trust problem. Fix the top crash first — one bad
> release costs more users than a slow first frame."

**Answer**
Phases: process start → first frame → usable (wallet and price on screen).

> "Instrument `reportFullyDrawn` and a macrobenchmark, then trace a cold start. Candidates: the Koin
> graph, the SQLDelight database opening on first resolution, the first candle fetch, chart
> preparation competing with the first frame. I would not guess — moving init to a background thread
> that then blocks the first query is a common fake win."

Cheapest first: lazy graph for unshown screens, defer analytics/Crashlytics until after first frame, a
baseline profile, one database open, the first chart payload off-main (already true).

Crashes: group by signature, fix the top by volume, treat ANRs separately — not crashes, not in
crash-free rate. Confirm the R8 mapping uploaded, or the 97% is a guess.

**Week one:** macrobenchmark baseline, mapping check, top-crash triage.

**Metric:** startup p90 by device tier, crash-free users per version, ANR rate.

**Risk:** chasing a crash that only hits one OEM. Rank by volume × severity.

---

## Case 6 — "Price alerts that work with the app closed." (compressed)

Clarify: freshness (seconds or minutes)? Is a missed alert worse than a late one? Battery budget?
Backend?

Three designs: in-app socket (running only), WorkManager poll (15-minute floor, battery-friendly,
late), server push (exact, needs a backend). "Late by 15 minutes" is usually a broken promise, so the
honest options are socket-while-foreground plus a labelled best-effort service, or a backend.

Answer: "I would not build alerting on the trading socket — a missed fill is money, a missed alert is
annoyance, different reliability classes. With no backend I'd ship foreground-only alerts and say so."

Metric: latency p95, and the share of alerts delivered after the price moved back.

---

## Case 7 — "Review this PR before it ships." (compressed)

See `06-CODE-REVIEW-DRILLS.md` for snippets and model comments. In the room: read it aloud in three
passes — correctness, lifecycle/threading, style — and label findings `blocker / should-fix / nit`.
Say what you would *not* block on. Reviewing is a communication test as much as a technical one.

---

## Case 8 — "Plan the Play Store launch." (compressed)

See `05-PERFORMANCE-AND-RELEASE.md`. One-line spine: policy first (FGS declaration, data safety,
permissions), then release engineering (signing, AAB, R8 and mapping upload, `targetSdk`), then
quality gates (crash-free, startup, ANR), then a staged rollout with a kill switch for the background
service.
