# START HERE — Senior Android, NEXT Ventures Dubai

This folder is a study pack for the Problem Solving round. One file per category.
Each question has: what is graded, a spoken answer, and the follow-up you should expect.

The round is 30–60 minutes, may have several interviewers from different departments, and the
brief explicitly says there is no perfect answer. They grade **process**: clarifying questions,
structure, trade-offs, and a short pitch. Your repo is the case material, so every answer below
is written to be defensible if they open it.

---

## The answer skeleton (use it every time)

1. **Clarify** — goal metric, who the user is, constraints, what has been tried, what success looks like. 3–5 questions, then stop.
2. **Frame** — one sentence: the problem, the constraint, the metric you will move.
3. **Split** — say the buckets out loud so they can follow. Product: activation / retention / monetisation. Incident: impact / contain / diagnose / fix / prevent. Android case: device & OS / app layer / data layer / policy.
4. **Quantify** — rough numbers with assumptions labelled. "Say when you are guessing" is a strength, not a weakness.
5. **Rank** — impact × confidence ÷ effort, and name what you are *not* doing.
6. **Pitch** — recommendation, first three actions, the metric to watch, the main risk. Under 90 seconds.

## The pitch template

> "Here is what I'd do: **X**. In week one: **A, B, C**. I'd know it worked when **M** moves from
> **a** to **b**. The biggest risk is **R**, and I'd de-risk it by **Z**. What I'm deliberately not
> doing is **Y**."

## Numbers to have loaded

| Fact | Value |
|---|---|
| Starting wallet | 10,000 USD, 0 BTC |
| Freshness window | 10 seconds, monotonic clock |
| Decimal precision | 34 significant digits, `TOWARDS_ZERO` |
| Tests | 281 (README claim — re-run and confirm before quoting) |
| Coverage | 86.1% on `sharedLogic` |
| File cap | 500 lines per Kotlin file |
| Chart intervals | 1m, 15m, 1h, 1d, 1w, 1M |
| Chart viewport | 30 default, 5–120 visible, 8-candle y-fit bucket |
| SDKs | minSdk 24, compile/target 37 |
| Toolchain | AGP 9.4.1, Kotlin 2.4.21, Compose MP 1.12.2, Koin 4.2.2, Vico 3.3.1 |

Do not invent the ones you have not measured: startup time, crash-free rate, frame drop percentage.
Say "I have not measured that yet; here is how I would" — that reads senior.

## Files

| File | Use it for |
|---|---|
| `01-CASE-STUDIES.md` | The five likely take-home-style cases, answered end to end |
| `02-ANDROID-SYSTEM-DESIGN.md` | Design questions: background fills, sync, alerts, KMP seam |
| `03-COMPOSE-AND-STATE.md` | Recomposition, state collection, ViewModels, chart performance, a11y |
| `04-LIFECYCLE-AND-BACKGROUND.md` | FGS rules, Android 15 cap, process death, rotation, duplicate fills |
| `05-PERFORMANCE-AND-RELEASE.md` | Cold start, jank, R8, Play launch, CI, baseline profiles |
| `06-CODE-REVIEW-DRILLS.md` | The "review this PR" exercise, with model comments |
| `07-CORRECTNESS-AND-MONEY.md` | Ledger invariants, decimals, the one-cent bug, atomicity |
| `08-PROJECT-DEEP-DIVE.md` | Walkthroughs and "defend this decision" questions |
| `09-BUSINESS-CASES.md` | Product cases for the non-Android interviewers |
| `10-BEHAVIOURAL.md` | NEXT's three principles, Bar Raiser stories, mentoring |
| `11-TRAPS-AND-SENIOR-SIGNALS.md` | What sinks seniors, and what to ask them |
| `12-LIBRARY-SELECTION.md` | Why each library, what it replaced, and the cost accepted |

## How to rehearse

- Do not memorise answers word for word. Memorise the **first sentence** of each answer and the **number** you will cite.
- Record yourself on five answers. Cut every sentence that starts with "basically" or "I mean".
- Practise the 20-second version of each. The interviewer will stop you; being interruptible is the skill.
- Rehearse one answer where you say "I would change that" about your own code. It is the single strongest senior signal.
