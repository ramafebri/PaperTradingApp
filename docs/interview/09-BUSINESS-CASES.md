# 09 — Business Cases

Warm-ups for non-Android interviewers: ten minutes, rough numbers, end on the metric.

---

## Q1. "D7 retention fell from 38% to 24% after a release. Diagnose it."

**Clarify**
- Which cohort — that week's installs, or all active users?
- One geography, device tier, or version?
- What shipped? Anything server-side too?
- Did acquisition change — campaign, featuring, price?

**Frame**
> "A 14-point drop is not taste. It is a broken loop, a different cohort, or a measurement change."

**Structure**
1. **Real?** Check the pipeline and the definition. A renamed event or changed timeout does this.
2. **Cohort?** Cheaper users from a campaign lower retention with nothing broken.
3. **Release?** Compare crash-free rate, ANR, startup, and the first-trade funnel with the last version.
4. **Loop?** Activation and crashes flat: look at session two — empty chart, stale data, broken notification.

**Answer**
> "I would bet on the return path: activation stays flat while retention collapses. Check day-2 return — does the app open with a price, does the chart load? Suspects: a stale quote with trading disabled, a chart that fails to render, a notification prompt that scares people off."

**Recommendation:** if it aligns with the release, halt the rollout and compare by version.

**Metric:** D7 by cohort and version; day-2 return as the leading indicator.

**Risk:** fixing the symptom (onboarding) while the cause is the quote feed.

---

## Q2. "80% open the app, 30% place one trade, 8% place five. Where is the leak?"

**Clarify**
- Over what window — day one, week one?
- Are the 8% of all installs or of the 30%?
- Does "place a trade" require a balance, a fresh price?

**Answer with arithmetic**
> "Of 100 installs, 30 trade once and 8 reach five — 27% of first-traders become habitual. The bigger loss is the 70 who never trade."

Two levers, same outcome:
- 30% → 45% first-trade at the same 27% habit rate → 12 habitual users.
- 27% → 40% habit at the same 30% first-trade rate → 12 habitual users.

> "Which is cheaper? First trade is blocked by trust and by the ticket: nobody knows what a limit order is, and 25/50/Max plus three linked fields is a lot of surface. Habit needs a reason to return — a watchlist, an alert, a daily summary."

**Recommendation:** fix the first trade — a guided order, preset amount, plain explanation. UI and copy, not a new system.

**Metric:** install → first trade within 24 hours; fifth trade within 14 days.

**Risk:** optimising for trades rather than learning, which attracts gamblers.

---

## Q3. "Pick a business model. Defend it."

Options: consumer subscription, B2B white-label, exchange affiliate, ads.

**Answer**
> "White-label first, subscription second, affiliate never, ads last."

- **White-label:** the simulation core is the asset, the buyer has distribution (exchange, educator, community), and one contract beats thousands of $5 consumers. No payment stack or store fees. $30k/year is $2.5k/month; a $5 subscription needs 500 users to match.
- **Subscription:** right long-term, wrong first — it needs retention you have not proven. Charge for depth (backtesting, history, analytics), not the core loop.
- **Affiliate:** pays per funded real account. The promise is practice, the revenue stops practice — and it makes you a financial promoter.
- **Ads:** kills the terminal feel, pays little at this scale.

**The line that lands:** "A business model that contradicts the product's promise is not a business model, it is a countdown."

**Metric:** pipeline (qualified white-label conversations) before revenue. Test with three design partners.

---

## Q4. "Users don't believe the simulated fills are real. What do you build?"

**Clarify**
- What do they doubt — price, timing, or accounting?
- Do they compare against an exchange side by side?
- Is the doubt a support ticket or churn?

**Answer**
> "Trust is evidence, not a message: every fill should explain itself, and the record should be portable."

- **Fill receipt:** price, timestamp, source session, quoted price at submission, why it filled.
- **Ledger export:** CSV of every row. A record you can take away beats a screen you must believe.
- **Independent check:** the market print behind the fill, with its trade ID, findable on the exchange.
- **Honesty about limits:** state the freshness window and zero fees. Users forgive a simplification they can see, not one they discover.

**Metric:** support contacts per 1,000 fills; a trust survey after the tenth fill.

**Risk:** a blockchain-style "proof" nobody reads. Evidence must be one tap away at the moment of doubt.

---

## Q5. "UAE-first or global English?"

**Clarify**
- Goal: revenue, users, or fundraising?
- Does it ever touch custody, advice, or real money? (Here: no.)
- Is there a local partner or licence?

**Answer**
> "UAE as a beachhead for partnerships and talent, global English for the product. Different decisions — do not bundle them."

- A simulator is not a virtual-asset service if it never holds, transfers, or advises on real assets — but check with counsel; "simulator" is not a magic word. VARA (Dubai), DFSA (DIFC), SCA (federal) are different regimes.
- The UAE gives proximity to exchanges, educators, and talent — the white-label buyer.
- Consumer growth is not geographic at launch; it is community-led and English-first.

**Recommendation:** product global, sell locally. Do not gate sign-up by country without a reason.

**Metric:** qualified partner conversations in the region, not downloads.

---

## Q6. "Where does AI fit without leaking financial data?"

**Answer**
> "Explanation and practice; never advice or execution."

- **Safe:** explain a fill plainly, summarise a week of trades, generate a practice scenario, answer "what is a limit order" from the app's docs.
- **Unsafe:** recommending a trade (advice), sending balances, orders, or PnL to a third-party model, letting a model pick an execution price.
- **Implementation:** on-device where possible; otherwise a redacted request — no amounts, no order IDs, no identifying timestamps. Telemetry's "no financial values" rule applies to prompts too.
- **Trust:** label generated text, keep it out of the ledger, never let it mutate state.

**Metric:** helpfulness rating on explanations; zero financial fields in prompts, enforced by a payload test.

---

## Q7. "Why would anyone use this instead of the free demo on the exchange they already have?"

Do not list features.

> "Three reasons, one concession.
>
> The exchange demo dies with the account, trades only that venue's listings, and exists to move you toward funding a real account. Ours is venue-independent, keeps a portable ledger, and teaches discipline rather than volume.
>
> Second, it optimises for the first trade; we can optimise for the fifth, because we do not earn when you trade.
>
> Third, mobile. A demo buried in a web terminal is not where a beginner practises.
>
> The concession: if all you want is a fake balance on Binance, use Binance. Our user wants to learn before a real account, and a record that outlives the venue."

**Then stop.** The concession makes the rest credible.
