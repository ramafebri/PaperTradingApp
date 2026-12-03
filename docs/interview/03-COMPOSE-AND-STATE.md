# 03 — Compose and State

## Q1. "A price tick arrives. What recomposes, and how do you know?"

**Clarify:** first frame or steady state? Visible, backgrounded or stopped?

**Answer**
> "One `StateFlow<AppUiState>`, collected once at the root. A new state invalidates the root, which
> passes it to the screen, so the screen always recomposes; everything expensive below it must not."

- Screens take `AppUiState`; leaves take only what they read, so stable parameters skip.
- Strong skipping is on by default: lambdas memoised, unstable parameters by identity, unchanged lists keep theirs.
- `AppUiState` is deliberately **not** in `compose-stability.conf`: stable would deep-compare candles, ledger and equity every tick.

Proof: Layout Inspector counts, `Composer.changed` vs `changedInstance` in decompiled output, a trace; a recomposing leaf reads the whole state or has an unstable parameter.

**Weak point:** `collectAsState` invalidates the screen every tick; the fix is cheap screens and narrow leaves.

---

## Q2. "Why `collectAsState` and not `collectAsStateWithLifecycle`?"

Do not defend this.

> "It should be `collectAsStateWithLifecycle`. `collectAsState` keeps collecting while the app is
> stopped, so state is delivered and recomposition scheduled with nothing visible. The store is
> app-scoped, so the cost is wasted delivery, not network — still wrong, and the first thing I would
> change; it never produced a wrong number, because the engine does not depend on collection."

---

## Q3. "Why no ViewModels?"

**Answer**
> "What must survive is the trading session, and it is app-scoped. A ViewModel per screen would
> duplicate or proxy it, and a proxy outliving the screen is a leak."

Buys one owner of money, no duplicated state, pure renderers, free rotation.

- No `SavedStateHandle`: amounts live in `AppUiState`, so rotation survives and process death does not. Persist the draft.
- No per-screen coroutine scope; the composition cancels screen-scoped work.
- Previews need fake `AppUiState`s, which the preview files build.

Add one for pagination with retry, a multi-step flow, or a long-lived effect, scoped to the nav entry.

---

## Q4. "Make a 1,000-candle chart smooth."

**Answer**
> "The model is the whole series, built once. Panning changes only the extras, and they change once
> per eight candles, so Vico reuses cached partials."

- Preparation — `ChartSeries`, decimal-to-`Double`, both layer partials — runs off the main thread, keyed on candles and interval; newer requests cancel older.
- Both panes share one scroll and one zoom state; the window publishes as a `ChartWindowPublisher` 8-candle bucket, axis accuracy against work per frame.
- Date ticks use a stride from label width, not a count, and no edge padding: padding inside `Zoom.Content` shifts the volume pane and pulls bars off their candles.
- The layer interpolator is remembered; Vico's default is per-composition and part of the `remember` key.
- `xStep` is explicit, or a missing candle shortens the step and compresses the rest.

Left: formatting during draw, draw calls, allocations. Measure first.

---

## Q5. "What did the stability configuration actually buy you, and how did you verify it?"

**Answer**
> "`sharedLogic` cannot depend on Compose, so the compiler cannot know its models are immutable. The
> config promises no `var` and no mutable collections; without it every model parameter is unstable
> and compared by identity."

Reports are empty on this toolchain, so I verify with `--rerun-tasks` and read the compiled composables: `Composer.changed` stable, `changedInstance` unstable. Editing the config does not reliably invalidate the compile.

Excluded: `AppUiState` (deep equals cost) and models carrying a `TimeMark` (a monotonic reading, not a value).

---

## Q6. "Accessibility review of this screen. What is wrong?"

- Bottom-nav icon is `Text(label.take(1))`: TalkBack says a letter, no `contentDescription`, under 48 dp on some densities.
- Order book and tape signal the aggressor side by colour alone.
- Numeric columns need `Modifier.semantics { }` grouping so TalkBack reads "price 64,210 dollars, quantity 0.5 bitcoin" as one unit, not six nodes.
- Dense tables and the chart axis need a 200% font-scale re-layout test, not a default screenshot.
- The chart is a drawing: give it a textual summary or an explicit "not available", never silence.

First: content descriptions and a TalkBack pass on the trade ticket.

---

## Q7. "How do you test Compose UI?"

**Answer**
> "Pure maths as pure functions, Android glue with Robolectric. No instrumented Compose tests yet; I
> would add them in order."

- `ChartGeometry`, `DateAxisTicks`, `EquityAxisFormat`, `SnappedPriceRange`, `ChartSeries`, `ChartPreparation` are plain functions tested on the JVM, so chart bugs are caught without a device.
- Robolectric covers the service gate, the notification builder, and Koin wiring (`AppWiringTest`).
- Missing: a ticket Compose test (amount, presets, validation, submit) and screenshot tests for the four screens. Ticket first; one test per critical flow beats pixel coverage.

---

## Q8. "State hoisting — where does the line sit here?"

**Answer**
> "Nothing stateful lives in a screen. Screens get an immutable state and a dispatch lambda: intent in,
> state out."

- Derived flags (`canSubmitOrder`, `canTopUp`) belong in `AppUiState`; the UI may format, never decide.
- Local state is only the meaningless: sheet open, scroll, focus.
- If it can be wrong about money, it is not local.

---

## Q9. "The sheet is open and the price ticks. What happens to the text field?"

**Answer**
> "The amount lives in `AppUiState`, so a tick re-emits the state and the field recomposes with the
> same string — safe, because the store owns the value and the field keeps no copy to fight the
> typing."

Rotation survives; process death does not. Fix with persistence, not a ViewModel.
