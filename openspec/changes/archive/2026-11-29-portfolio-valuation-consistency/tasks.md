# Implementation Tasks

Each task is scoped to at most two hours. Logic tasks include focused tests using the existing
kotlin.test/fake conventions. UI behavior is verified manually with deterministic preview state;
this change adds no Compose UI-test suite.

## 1. Spec and setup

- [x] 1.1 Create the branch from `origin/main`, confirm a clean tree and that the branch base equals
      the fetched main tip.
- [x] 1.2 Write `proposal.md`, `design.md`, `specs/portfolio/spec.md`, and this task list; add the
      valuation decision to `openspec/project.md` and `config.yaml`.
- [x] 1.3 Run `openspec validate portfolio-valuation-consistency --strict`.

## 2. Domain valuation

- [x] 2.1 Add `ValuationQuote` and sealed `Valuation` (`Live`, `Stale`, `CashOnly`, `Unavailable`)
      in `domain/model/Valuation.kt`; reshape `Portfolio` to `(averageEntry, valuation)`.
- [x] 2.2 Replace `PortfolioAccounting.value` with `valuation(wallet, quote, live)` implementing the
      zero-BTC exact case and the live/stale/unavailable cases in exact decimal arithmetic.
- [x] 2.3 Test the valuation matrix: live, stale with as-of, cash-only with and without a quote,
      BTC with no quote, reserved balances, and a fully closed position.

## 3. Session state

- [x] 3.1 Rename `AppUiState.latestPrice` to `livePrice`, add `displayQuote`, and make
      `priceAvailability` a computed property of the two.
- [x] 3.2 Add `session/PortfolioProjection.kt` with `withDerivedPortfolio()` and test it as a pure
      function.
- [x] 3.3 Route every `TradingSessionStore` mutation through one `update` that derives the
      portfolio; remove the five explicit recomputations and the `portfolio()` helper.
- [x] 3.4 Set both quote fields on ticks, clear only `livePrice` on disconnect, background,
      reconnect, and freshness expiry; keep the equity series on `livePrice`.
- [x] 3.5 Rename the eligibility wiring in the Android module, iOS factory, test harness, and the
      Swift session model.

## 4. Session tests

- [x] 4.1 Add `PortfolioValuationSessionTest`: live, disconnect keeps the stale total, reconnect
      before a tick stays stale, first tick is immediately live, cash-only offline, cold start with
      BTC unavailable.
- [x] 4.2 Update existing tests for the rename without weakening them: disconnect, background, and
      reconnect still expose no price to execution.
- [x] 4.3 Update the equity series integration assertion and assert with a fake store that
      `rebuild` receives a price only while `livePrice` is present.

## 5. Android presentation

- [x] 5.1 Add `ValuationText.kt` (headline, caption, unrealized PnL) and unit-test every status.
- [x] 5.2 Render headline, banner, unrealized PnL, and `TotalEquityCard` from the same valuation;
      remove the wallet fallback and append the live chart point only when live.
- [x] 5.3 Update previews for live, stale, cash-only, and unavailable; add `Valuation` and its
      variants to `app/compose-stability.conf`.

## 6. Documentation and verification

- [x] 6.1 Record the valuation and `livePrice`/`displayQuote` invariants in `AGENTS.md`.
- [x] 6.2 Run `:sharedLogic:testAndroidHostTest`, `:app:testDebugUnitTest`, `:app:assembleDebug`,
      `detekt`, and `:sharedLogic:compileKotlinIosSimulatorArm64`.
- [ ] 6.3 Manual Android pass: offline with BTC (stale + as-of, trading disabled), reconnect
      (stale until the first tick, then live without a flash), background/resume, zero-BTC offline
      (exact cash), cold-start offline with BTC (`—`), headline equals equity card.
- [x] 6.4 Verify no buy, sell, top-up, or withdraw action sends a trading network request.
