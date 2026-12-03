# 06 — Code Review Drills

A ten-minute review tests **judgment and communication**, not whether you spot a missing `remember`.
Label severity, say what you would not block on, and ask a question.

> **Blocking / should-fix / nit** — what is wrong, why it matters here, the smallest fix.

Correctness → threading → style. Never lead with style.

---

## Snippet 1 — money in `Double`

```kotlin
fun unrealizedPnl(entry: Double, mark: Double, qty: Double): Double =
    (mark - entry) * qty
```

**Blocking.**
> "Money cannot be `Double`: `0.1 + 0.2` is already wrong and compounds over partial fills. Divide only
> through `divide34` (34 significant digits), round at display, `Decimal` in and out; `Double` only for
> chart pixels."

---

## Snippet 2 — unstructured concurrency

```kotlin
fun refresh() {
    GlobalScope.launch {
        repository.reload()
    }
}
```

**Blocking.**
> "`GlobalScope` has no owner, so nothing cancels or awaits it: it outlives the test and the screen.
> Use a `suspend fun` on the caller's scope, or an injected scope with a `SupervisorJob`. No dispatcher,
> so the work inherits the caller's — possibly Main."

---

## Snippet 3 — blocking the main thread

```kotlin
Button(onClick = { runBlocking { store.submitOrder() } })
```

**Blocking.**
> "Blocks the frame on a database write plus a socket round trip: jank, or an ANR when the network
> stalls. The click dispatches an intent and returns; the store owns a scope and a mutex. Errors go in
> state."

---

## Snippet 4 — a `remember` with no key

```kotlin
val formatted = remember { formatUsd(price) }
Text(formatted)
```

**Blocking.**
> "Captures the first price and never updates: with no keys it computes once per composition entry.
> Key it on `price`, or drop `remember`. A cache without a key is a stale read."

---

## Snippet 5 — an effect doing a user action

```kotlin
LaunchedEffect(Unit) {
    store.placeOrder()
}
```

**Blocking.**
> "Keyed on `Unit`, it runs every time the composable enters composition, even after a configuration
> change. Placing an order is a user action and belongs in the click handler; effects are not commands.
> After navigation, carry the intent through the store."

---

## Snippet 6 — collecting in a leaf

```kotlin
@Composable
fun PriceLabel() {
    val state by store.state.collectAsState()
    Text(state.livePrice?.price ?: "—")
}
```

**Should-fix (blocking if it is on a hot path).**
> "Collects while stopped, and reading all of `AppUiState` recomposes on every field change for one
> price. Pass the string in, or collect a narrow flow with `collectAsStateWithLifecycle`."

---

## Snippet 7 — mutable state exposed

```kotlin
data class UiState(
    val orders: MutableList<Order> = mutableListOf(),
)
```

**Blocking if it is in the stability config.**
> "A mutable list breaks two contracts: Compose cannot see the mutation, and `equals` no longer
> describes the value. Use `List<Order>` and a new instance on change."

Listed stable, the promise is false; the compiler skips a changed subtree.

---

## Snippet 8 — I/O in composition

```kotlin
val wallet = remember { db.walletQueries.select().executeAsOne() }
```

**Blocking.**
> "Reads the database on the main thread during composition and never updates after a trade: jank/ANR
> and wrong-number risk. The wallet belongs in observed state."

---

## Snippet 9 — modifier order

```kotlin
Modifier
    .clickable { onClick() }
    .padding(16.dp)
    .background(surface)
```

**Should-fix / nit depending on intent.**
> "Order changes meaning: here the click target includes the padding and the background sits inside it.
> Tappable edge to edge? `clickable` after `padding`. Ripple over the padding? Keep it first."

---

## How to deliver the review

1. **Ask:** "What is this change for, and what is riskiest?"
2. **Label severity** and the impact in a line.
3. **Separate blocking from taste** — "I wouldn't block on naming."
4. **Smallest fix**, not a rewrite.
5. **Ask for the test** that would have caught it.
6. **Say one true good thing** — can you work with people?

---

## If they ask you to review your own repo

Three this week:

1. `collectAsState` at the root, not `collectAsStateWithLifecycle`.
2. `POST_NOTIFICATIONS` on first frame, not at the moment of value.
3. `allowBackup="true"` over a wallet database.

Then structural: no CI, no instrumented tests, unused `navigation3`, an FGS type needing a Play policy
answer. Three and a reason is senior; twenty is junior.
