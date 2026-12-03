# 12 — Library Selection

A library choice is a trade-off, not a preference. For every choice, say four things:

> **The constraint → the alternative I rejected → the cost I accepted → what would change my mind.**

Versions live in `gradle/libs.versions.toml`, which is the only place they are allowed to live.

---

## The short version

| Area | Choice (version) | Why this one | Main alternative, and why not | Cost accepted |
|---|---|---|---|---|
| Language and sharing | Kotlin Multiplatform 2.4.21 | One implementation of the money rules for Android and iOS | Flutter or React Native put accounting in Dart and add a second runtime; native-only duplicates the rules | Platform APIs need ports; tooling is slower than a single-platform app |
| UI | Compose Multiplatform 1.12.2 | Kotlin-native, state-driven, same mental model on both platforms | XML Views are imperative and verbose; Android-only Compose gives up the reuse path | Alpha-stage Material3, version drift, stability configuration needed across the module boundary |
| DI | Koin 4.2.2 | Multiplatform, no code generation, small surface | Hilt is Android-only and needs KSP; manual wiring does not scale past a dozen objects | Errors appear at runtime, so a wiring test is mandatory |
| Local database | SQLDelight 2.4.1 | Compile-checked SQL, typed queries, real migrations, one API for Android and iOS | Room is Android-first and needs KSP; raw SQLite has no types; Realm's Atlas SDK was deprecated; DataStore is not relational | SQL is written by hand; migrations and snapshots must be maintained |
| Networking | Ktor Client 3.6.2 (OkHttp engine) | One API for REST and WebSockets on both platforms | Retrofit is Android-only and has no WebSocket story; Fuel is less mature for sockets | An abstraction layer, and engine-specific quirks |
| JSON | kotlinx.serialization 1.13.0 | Compiler-generated, no reflection, strict parsing — right for untrusted market data | Gson is reflective and permissive; Moshi needs KSP and is less strict | Models must be annotated; schema changes need defaults |
| Concurrency | kotlinx.coroutines 1.11.0 + Flow | Structured concurrency, cancellation, test schedulers | RxJava is heavy and not multiplatform; LiveData is Android-only; callbacks lose cancellation | Cold-flow semantics take discipline; virtual time in tests is a trap |
| Money | ionspin bignum 0.4.0 | Arbitrary precision and multiplatform | `java.math.BigDecimal` is JVM-only and cannot live in `commonMain`; `Double` cannot be money | A wrapper type and a division rule (`divide34`, `TOWARDS_ZERO`) |
| Time | kotlinx-datetime 0.8.0 | `Instant` and time zones on both platforms | `java.time` is JVM-only; ThreeTenABP is Android-only | Two clocks to keep straight: wall clock for timestamps, monotonic for freshness |
| Charts | Vico 3.3.1 | Compose-native candlestick and column layers, model producer with extras | MPAndroidChart is View-based and stale; a custom Canvas is months of work | Custom axis and viewport code — and the pitfalls that come with it |
| Telemetry | Firebase Analytics + Crashlytics (BoM 35.2.0) | Free, Play-integrated, mapping upload retraces release crashes | Sentry has better ANR and performance views; a custom backend needs a backend | Data leaves the device; a strict rule that no financial value is ever sent |
| Debug networking | Chucker 4.4.0 (debug only) | In-app inspection, no proxy setup | Flipper is heavier; mitmproxy needs a laptop and certificates | Debug-only, so release behaviour differs |
| Testing | kotlin.test + JUnit4 + MockK + Robolectric | Fast JVM tests, real Android resources, no device needed | Instrumented tests are slow and need hardware; Paparazzi is screenshot-specific | Shadows can lie; no real-device coverage |
| Navigation | Hand-rolled `Destination` enum | Four tabs, one activity — a library is overhead | Navigation Compose and Navigation 3 both cost more than the problem | No back stack, no deep links |

---

## The three decisions worth defending at length

### 1. Kotlin Multiplatform, not native-only

**Constraint:** the same money rules must run on two platforms, and two implementations will
eventually disagree about a balance.

**Why it wins:** accounting, validation and market-data mapping exist once. The tests exist once. A
bug fixed in `divide34` is fixed everywhere.

**Why it could lose:** one developer pays a tooling tax for a second platform that has no users yet.
If the product stayed Android-only forever, native would have been simpler.

**What would change my mind:** if the shared module had to expose platform types in its public API, or
if the team had no Kotlin experience on iOS.

### 2. SQLDelight, not Room

**Constraint:** the ledger must be queried with real SQL, migrated safely, and behave the same on
Android and iOS.

**Why it wins:** queries are checked at compile time, `verifyMigrations = true` fails the build on a
schema mismatch, and transactions are explicit. For money, "the compiler checked my SQL" is worth
more than "the ORM generated it".

**Why it could lose:** Room now supports KMP too, has more documentation, and its KSP setup is
familiar to most Android teams. SQLDelight asks you to write and version SQL yourself.

**What would change my mind:** a team that already knows Room, or a schema simple enough that
migrations are not a real risk.

### 3. Vico, not a custom Canvas

**Constraint:** candlesticks plus a volume pane, pan and zoom, a date axis, and no time to build a
charting engine.

**Why it wins:** the hard parts — model producer, layer partials, zoom content, axis placement —
already exist and are Compose-native. The app only writes the parts specific to candles.

**Why it could lose:** the library's defaults are wrong for this domain. The y-axis step comes from
price magnitude, not the visible range; an unclamped axis width can blank the chart entirely; the
default x step compresses the series when a candle is missing. All of that is now custom code and
documented pitfalls.

**What would change my mind:** a second platform needing the same chart, or a feature Vico cannot
express without fighting it.

---

## Where I would change my mind today

Say these before the interviewer finds them — it is the strongest part of this answer.

- **`navigation3` is declared and unused.** Either adopt it or remove it. An unused dependency in
  the catalog is a false signal about the architecture.
- **`material-icons-extended` is on 1.7.8 while Compose Multiplatform is 1.12.2.** It works because
  the artifact is icon resources, but it is version drift and will bite on the next upgrade.
- **Koin trades compile-time safety for simplicity.** If the graph grows past a few dozen
  definitions, Hilt's compile-time checks start to win — but Hilt is not multiplatform, so the trade
  would be architectural, not local.
- **Firebase is chosen for cost and Play integration, not for the best diagnostics.** Sentry is
  better at ANR and performance; the reason not to use it is one less SDK and one less bill.
- **The charting decision is the most expensive to reverse.** Nothing else in this list would take
  more than a week to replace.

---

## The 20-second answer

If they ask "why this library?", do not list features. Use the shape:

> "The constraint was X. I picked Y because it is the only option that does X on both platforms /
> without a backend / with compile-time checks. The cost is Z, and I would revisit it if W."

Example: "The constraint was exact money math in shared code. `java.math.BigDecimal` is JVM-only, so
I wrapped `bignum` behind a `Decimal` type and forced every division through `divide34`. The cost is
an extra type and a rule I have to enforce in review. I would revisit it if the library stalled and
the wrapper made a swap cheap — which it did, deliberately."
