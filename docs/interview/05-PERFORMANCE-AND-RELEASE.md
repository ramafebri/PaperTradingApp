# 05 — Performance and Release

Performance is graded on measurement discipline, release on whether you shipped.

---

## Q1. "Cold start is three seconds. Where does it go?"

**Answer**
> "I would not guess. Three numbers — process to first frame, first frame to usable, usable to first
> price — each traced."

1. **Koin graph.** The root injects the store — database, four stores, five network sources, executors — on the main thread.
2. **SQLDelight open.** Opens on first use; the wallet read precedes any balance.
3. **First market fetch.** REST candles; the chart waits.
4. **Chart preparation.** Off the main thread, but competing with the first frame.

Fixes: defer Crashlytics/Analytics past the first frame; lazy order-book and ticker sources; a **baseline profile** so first-run JIT is paid at install; one database singleton; `reportFullyDrawn`.

Trap: background work the first frame blocks on.

---

## Q2. "The trade tape updates twenty rows a second and the list janks."

**Answer**
> "Twenty updates a second is a design problem before a performance one. Does the user need every row,
> or the newest ten?"

- `LazyColumn` with a stable `key` per print, so rows are reused.
- Pre-format or `remember`; no allocation in composition.
- Append at the head, cap the list, never rebuild per tick.
- Keep the slice narrow: `List<Print>`, not `AppUiState`.
- Check a parent reading `livePrice` is not recomposing the screen.

Metric: jank rate and p90 frame time while live, on the worst device; does 20 updates beat 4?

---

## Q3. "What could leak in this app?"

**Answer**
> "Anything holding a Context or a callback beyond its owner."

- The service scope holds singletons and is cancelled in `onDestroy`.
- Koin holds the application Context, never an activity.
- Ktor's engine and sockets must close on reconnect, or each leaks a thread.
- Chart states are per interval; a retained `PreparedChart` is bounded to one object.
- The real risk is **collectors**: `collect` without a lifecycle keeps the tree alive.

Check: LeakCanary, StrictMode for main-thread IO, 50 reconnect cycles.

---

## Q4. "R8 is on. What breaks, and how do you find it before users do?"

**Answer**
> "Release-only failures come from reflection, serialization and generated code; only testing the
> release build finds them."

- kotlinx.serialization needs its serializers; polymorphic or generic cases can need keep rules.
- SQLDelight generated classes and Ktor's reflective bits are suspects; Firebase ships its rules.
- Upload the mapping file, or traces are unreadable; the project keeps `SourceFile` and `LineNumberTable` and renames the source back — what retrace needs.
- `isMinifyEnabled` and `isShrinkResources` are on, so a debug-only test proves nothing.

Add a CI smoke test on the minified build: launch, one market order, one limit order, rotate, background.

---

## Q5. "Plan the Play Store launch."

**Answer, in order of "can block you"**

1. **Policy.** FGS type declared, `dataSync` justified; data safety: market data leaves the device, no personal data, Firebase Analytics the exception; `INTERNET`, `ACCESS_NETWORK_STATE`, `POST_NOTIFICATIONS`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_DATA_SYNC`, each with a reason; not advice, not a brokerage.
2. **Release:** Play App Signing, AAB, version code, current `targetSdk`, R8 with mapping upload, staged rollout, a streaming kill switch.
3. **Gates:** crash-free users and ANR against target, startup within budget, one low-end pass.
4. **Store:** screenshots, short description, privacy policy URL.

I would not launch without the paused-background state.

---

## Q6. "What CI would you add, in what order?"

**Answer**
> "Order by most expensive bug caught per minute of CI."

1. Build + unit tests on every push — there is no CI configuration today.
2. Robolectric, including the Koin wiring test, which catches a broken graph before runtime.
3. Detekt and lint, **report-only today**, ratcheted to fail on new issues.
4. Release build with R8, a smoke test, mapping upload.
5. Instrumented tests on an emulator matrix — one API level, the ticket flow.
6. Nightly macrobenchmark for startup and jank; publish numbers, not pass/fail.

Trap: blocking detekt and lint on existing findings; the gate then gets disabled.

---

## Q7. "Baseline profiles — what do they buy, and what do they not?"

**Answer**
> "They remove interpretation and JIT cost from the first runs of the listed paths; they do not make
> slow code fast."

- Generate with a macrobenchmark covering startup, the market screen, the trade ticket.
- Ship `baseline-prof.txt`; the build merges an art profile, but no generated baseline profile source exists in the repo.
- Verify with a cold-start macrobenchmark on a low-end device, after clearing the profile.
- No help on the first launch after install — the profile compiles at install — so never promise "instant".

---

## Q8. "Look at this build file. What would you change?"

- **No CI and no instrumented test source set.** The biggest gap for a team.
- **`navigation3` declared but unused.** Adopt or drop it; it misstates the architecture.
- **JVM target 11** under AGP 9.4.1 and Kotlin 2.4.21; 17 unless a dependency pins it.
- **`material-icons-extended` 1.7.8** against Compose Multiplatform 1.12.2 — drift that becomes a runtime `NoSuchMethodError`.
- **Detekt and lint report-only.** Fine solo, not for four.
- **`allowBackup="true"`** over a wallet database — see `07-CORRECTNESS-AND-MONEY.md`.

