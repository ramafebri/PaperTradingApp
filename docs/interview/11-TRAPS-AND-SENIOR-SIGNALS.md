# 11 — Traps and Senior Signals

## The traps

1. **Solving before clarifying.** The brief says it. Three to five questions, then "So the constraint is X, and success is Y."
2. **A list with no ranking.** Ten options is a brainstorm. Pick one, say why, say what you dropped.
3. **Answering the wrong discipline.** Architecture on a business question reads junior; market sizing on an engineering question reads evasive.
4. **Vague quantities.** "A lot", "much faster", "significant". Use a number, labelled as an assumption.
5. **Forgetting who pays.** Every product case hides a business-model question. Name the customer first.
6. **Ignoring regulation in a Dubai fintech.** One sentence, not a law degree: "I would check VARA/DFSA before launch."
7. **Defending every decision.** Seniors say "I would change that". Naming a weak choice first reads stronger than defending it.
8. **Overclaiming verification.** Never say iOS works: "the shared core compiles for iOS; I have not run the UI."
9. **Monologues.** Past 90 seconds without a check-in ("shall I go deeper on matching?") you lose the room.
10. **No questions for them.** "Do you have questions?" is graded. Have three.
11. **Over-engineering the case.** Smallest thing that tests the hypothesis. Say "cheap version first" out loud.
12. **Pretending the repo is perfect.** They can read it. Name the three first: root-level `collectAsState`, a first-frame permission request, and `allowBackup` over the wallet database.

---

## What senior sounds like

- **Constraint first.** "The constraint is the six-hour cap; inside that, here is the design."
- **Correctness classes.** "A missed fill is money; a missed alert is annoyance. Different budgets."
- **Explicit non-goals.** "I am deliberately not doing X; it doubles the surface for no learning."
- **Measurement.** "p90 frame time below 16 ms on the worst device."
- **Risk, named.** "Play may reject the service type, so I check before polish."
- **Reversal.** "I was wrong about that, and here is what changed my mind."
- **Interruptibility.** "There are two parts — shall I take the second now?"
- **Ownership of the whole.** "That is a product decision; I would bring two options and the cost of each."

---

## Three questions to ask them

Ask two, not five.

1. "What do the first 90 days look like — a product near launch, or a build-from-zero bet?"
2. "How do Android and the backend split ownership? I care where the boundary sits."
3. "What does 'Product First' mean day to day — do engineers sit in customer conversations?"

A fourth, if the room is warm: "What is the biggest engineering constraint right now — release cadence, shared code, or hiring?"

---

## If you freeze

Say this out loud. It buys ten seconds and looks deliberate.

> "Let me restate the problem so I do not solve the wrong one... The goal is X under constraint Y. Three parts: the data, the user path, the platform limit. I will take them in that order."

## If you do not know

> "I do not know off the top of my head. I would check A, then B, and know within an hour."

Never invent an API behaviour: "my recollection is X; I would verify it against the platform docs before committing to a design."

---

## Day-of checklist

- Join five minutes early; test screen share and audio.
- Keep `00-START-HERE.md` open on a second screen, not the whole pack.
- Repo open at `PaperTradingApp.kt`, `TradeStreamService.kt`, `ExecutionEligibility.kt`. Know what each proves.
- Water, paper, pen. Write the interviewer's constraints down — visible notes read as listening.
- Budget: 5 minutes clarifying, 30 solving, 10 for their questions, 5 for the pitch.
