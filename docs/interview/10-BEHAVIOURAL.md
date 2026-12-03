# 10 — Behavioural and NEXT's Values

Three principles: **Take Ownership and Deliver Outcomes**, **Invent and Simplify**, **Product First**. The Bar Raiser round reuses these stories.

One story per answer, 90 seconds, end with what changed because of you. "I" for your decisions, "we" for the team's. Never claim a result you cannot describe the measurement of. Each story is from this repo — swap in your real detail; if it did not happen, do not use it.

---

## Q1. "Tell me about a problem you fixed that nobody assigned you."

**Principle:** Take Ownership and Deliver Outcomes.

> "The equity chart drew nothing for one large-balance account — no line, grid, or labels, and nobody had filed it. I treated it as a trust failure: showing nothing is worse than showing an error.
>
> Layers, not guesses: data, model, axis. Data was fine. The y-axis width was unclamped, so a wide label made the layer bounds empty and the host returned before drawing.
>
> I fixed the formatter (compact above a million, scientific above a trillion), capped the end axis width, and tested it. A chart that fails silently is a product bug."

**Follow-up:** "I tested extreme values because I did not trust the axis; it was found by trying to break it."

---

## Q2. "Tell me about something you simplified."

**Principle:** Invent and Simplify.

> "The session store did nine jobs: routing, order entry, limit matching, chart loads, wallet, signals, background streaming. One file, every feature harder to test.
>
> I split it into a state holder plus controllers, split the tests into fixtures and one class per area, and kept the public surface identical. Behaviour did not change; a new feature has one home, and a failing test names the area.
>
> Cost: a flow spans three files. I would do it again, but document the flow once — indirection without a map is just hiding."

**If pushed — "why not wait?"** "It already hurt: the file hit the 500-line cap and tests were failing for unrelated reasons."

---

## Q3. "When did an engineering constraint change a product decision?"

**Principle:** Product First.

> "Background limit fills. The promise is 'your order fills while the app is closed', and Android does not allow that unconditionally: a foreground service can be refused, OEMs kill it, and Android 15 caps a `dataSync` service at six hours a day.
>
> I could have shipped it and let it fail silently. Instead there is an explicit 'matching paused' state with a reason, and copy that does not promise what the platform cannot guarantee.
>
> Engineering would say 'keep the service alive harder'; the product answer was honesty about the boundary."

---

## Q4. "Tell me about a disagreement."

Use a real one: the position, the evidence, how you resolved it, what you changed.

> "A reviewer wanted the candle chart to slice the model to the viewport — intuitive, but it makes panning step whole candles and rebuild both charts on every pointer event.
>
> So I built the smallest comparison: the same pan, both approaches, traced. The sliced version spent its time rebuilding; the full-series one published extras once per eight candles.
>
> I stopped arguing from principle and started bringing a measurement."

**If it was with a manager:** "I escalated once, privately, then committed once the decision was made."

---

## Q5. "Tell me about a failure."

Pick a real one with a consequence and a fix.

> "I built the iOS shell before validating that anyone wanted the Android app. It proved the seam, which I am glad exists — but it was engineering-driven sequencing, and it cost weeks that belonged to the loop that decides whether the product works.
>
> The correction: stop adding platforms, instrument the funnel. 'It will be cheaper later' only holds if you are still alive later."

**Do not** use a failure that is secretly a strength ("I care too much"). They hear it every week.

---

## Q6. "Tell me about working with no spec."

> "No spec at the start. I wrote the product decisions down first — currency labelling, freshness, decimals, wallet meaning — because they are expensive to reverse. Then the smallest vertical slice: live price, one order type, a ledger.
>
> Rule before code, then test the rule not the screen. When I changed my mind, the spec changed first."

**Senior signal:** "Ambiguity is fine if you make assumptions visible; it is expensive when they stay in your head."

---

## Q7. "How do you mentor?"

They are hiring a senior, so this counts even with no reports.

> "By narrowing the problem, not taking it: ask what they ruled out, then give the smallest next experiment.
>
> In review I label severity, and give the why in one sentence — 'this is a stale read because `remember` has no key' teaches; 'use a key' does not.
>
> I leave the code teachable: the Decimal and atomic-commit rules sit where the code is."

**Follow-up — someone you levelled up:** have one, with what they can now do independently.

---

## Q8. "How do you say no to a stakeholder?"

> "Yes to the outcome, no to the mechanism. 'We can have onboarding this sprint; we cannot also have a second asset, because both touch the ticket and only one teaches us anything.' Then the cost: what moves, what slips, what stops.
>
> If it is still yes, I write down what we are not doing."

---

## Q9. "You are behind on an estimate. What do you do?"

> "I raise it the day I know, not the day it is due, with options not a status: smaller version, moved date, or an extra person (usually later). I say what I got wrong; a repeated estimate error is a process problem."

---

## Q10. "Why NEXT? Why Dubai?"

Do not flatter. Connect three things:

> "The work: a venture builder ships products with small teams — end-to-end ownership instead of a ticket queue. The domain: I have spent real time on a trading product, and I care about execution correctness, trust, and mobile performance under live data. The stage: you are building and validating, and I would rather be early.
>
> Dubai because the fintech and trading ecosystem is concentrated here and moving, and I would rather be in the room where partnerships happen."

**If asked "why leave":** growth and scope, one sentence, no criticism of the current employer.

---

## Q11. Bar Raiser: "What is the most impactful thing you have built, and how do you know?"

> "The execution and accounting core of the trading simulator. It is invisible in a demo, which is why it counts: it makes the product's central claim true.
>
> Measurable three ways: 281 tests with 86.1% coverage on the shared core, the invariants hold under host tests against the real schema, and the failures I care about are structurally impossible — a fill cannot happen on a stale price, and a balance cannot change without its ledger row.
>
> Honest limit: I have not measured whether users care. That is a product question."

---

## Q12. "What does senior mean to you?"

> "Scope: I own the outcome, including the parts that are not code. Judgment: I can say what not to build, and be wrong in public without defending it. Leverage: the team ships better because of how I review and write."

Also the answer to "why hire you over another senior Android engineer". Keep it ready.
