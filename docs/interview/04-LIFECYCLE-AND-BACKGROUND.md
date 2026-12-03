# 04 — Lifecycle, Process Death, Background

## Q1. "Android 15 caps `dataSync` at six hours a day. Your limit orders are still open. What happens?"

**Answer**
> "`dataSync` gets six hours in 24 on Android 15. At the end `onTimeout(startId)` fires and I stop
> cleanly; matching stops, orders stay in the database, reopening restarts streaming."

- `startForeground(..., FOREGROUND_SERVICE_TYPE_DATA_SYNC)` on Q+, plain `startForeground` below.
- `onTimeout` calls `stopSelf(startId)` and clears the background-streaming flag.
- `startForeground` is wrapped: `IllegalStateException` covers `ForegroundServiceStartNotAllowedException`, `SecurityException` a missing `FOREGROUND_SERVICE_DATA_SYNC`; the app stops and logs.

`dataSync` fits market data but not a matching engine, and Play wants justification; `specialUse` needs written review; only server-side matching removes the question.

If matching pauses, say so — notification and in-app state with a reason — or the user trusts an order nobody watches.

---

## Q2. "Where do you start the foreground service, and why there?"

**Answer**
> "In `MainActivity.onStart`: Android 12+ forbids a foreground start from the background, and
> `Application.onCreate` runs before the app is visible, even under a broadcast."

- `ServiceStartGate` keeps it idempotent; a companion object because this is synchronous process state, not a preference; the app is single-process.
- It remembers a user stop until the app reopens and records a failed start for the UI.
- The service calls `store.start()`, idempotent, so a system restart resumes matching.

---

## Q3. "Process death while a limit order is open. What survives?"

**Answer**
> "The order, the reservation and the ledger. Not the socket, not in-memory state, not a typed amount
> in a form."

- The order row and its reservation commit together; neither exists without the other.
- On restart the service re-reads open orders. `START_STICKY` asks for recreation; a refused promotion stops cleanly and resumes when visible.
- A committed fill survives; only its notification can be lost. A trade crossing while the process is dead and the service stopped is unmatched, and that must be visible.

---

## Q4. "Rotation versus process death. What survives each?"

**Answer**
> "Rotation: everything, because the store outlives the activity and there is no ViewModel. Process
> death: only what is persisted or in `rememberSaveable`."

| State | Rotation | Process death |
|---|---|---|
| Wallet, orders, ledger | survives (database) | survives |
| Typed amount, selected side | survives (store) | lost |
| Current tab, sheet flags | survives (`rememberSaveable`) | survives |
| Scroll position | usually survives | lost |
| Chart viewport | recreated per interval | lost |

Change: persist the draft if users lose real work; a small table beats a ViewModel.

---

## Q5. "How do you prevent a duplicate fill or a duplicate notification?"

**Answer**
> "One matcher, one mutex, one transaction, monotonic notification IDs."

- `LimitOrderManager` serialises mutations behind a mutex: two ticks cannot fill one order.
- Settle closes the order and writes the fill in one transaction; a second attempt finds no open order, so idempotency is structural.
- One collector, an `AtomicInteger` per notification, so fills never overwrite each other.
- The collector subscribes **before** `store.start()`; a fill before then is invisible.

---

## Q6. "Doze, OEM battery savers, and the user swiping the app away."

**Answer**
> "Three failures, three symptoms."

- **Doze** suspends network and jobs; a foreground service is exempt, which is why it exists.
- **OEM savers** (Xiaomi, Huawei, Samsung) kill harder than AOSP and ignore foreground status: detect, tell the user, document the workaround.
- **Swipe away** removes the task; a started service can survive, on some OEMs it dies. `START_STICKY` is a request.
- Instrument a non-financial stop event with a reason code (timeout, start refused, socket closed, user stop).

---

## Q7. "Notification permission is denied. Does background streaming still work?"

**Answer**
> "Yes — the trap. Since Android 13, denying `POST_NOTIFICATIONS` does not stop a foreground service;
> the notification is just absent and the service appears in the Task Manager."

- No ongoing notification, so no stop action; fills are dropped silently.

The permission is part of the fill-delivery contract: if denied, say fills are visible only in-app. Today it asks on first frame via `LaunchedEffect(Unit)`; ask at the first limit order, explain why, degrade visibly.

---

## Q8. "What happens if the service is started but `startForeground` throws?"

**Answer**
> "The service stops itself and returns `START_NOT_STICKY`; the app logs a non-financial reason and
> streams only in the foreground."

A failed promotion is a background service that will be killed; continuing on Android 12+ would crash. The gate records it so the UI shows "background fills are off".

---

## Q9. "Battery. How would you measure and reduce it?"

**Answer**
> "Measure first: Battery Historian for a background session, Perfetto for wakeups and network. Then
> attack the biggest contributor."

Contributors: a 1-second price stream, an aggregate-trade stream and a 60-second ticker — display-only, so it stops with the screen. Reductions: one socket, backoff, no polling without open orders or a visible chart.

Battery work only when it changes what the user can see or act on.
