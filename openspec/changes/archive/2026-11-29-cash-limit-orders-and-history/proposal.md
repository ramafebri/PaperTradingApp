# Proposal: Document cash management, limit orders, and history filtering

## Why

Three implemented features have no requirement text: simulated top-ups and withdrawals, limit-order entry and management, and the paginated, side-filterable history. Their behavior lives only in code and in the README/AGENTS product overview, so OpenSpec cannot verify or preserve it.

## What Changes

- Add portfolio requirements for simulated top-ups and withdrawals: positive two-decimal USD amounts, idempotent cash-flow rows committed with the wallet mutation, and no payment rail.
- Add a portfolio requirement for the year-to-date trade statistics shown on the Portfolio screen.
- Add paper-trading requirements for limit-order entry and reservation, and for cancellation and modification.
- Add mobile-experience requirements for the Top Up and Withdraw screens and for history filtering and paging.
- No behavior changes: this change records what the app already does.

## Out of Scope

- Wallet reset, deposits from a payment rail, or any real-money movement.
- Order types beyond market and limit.
- Changes to execution, accounting, persistence, or UI behavior.

## Success Criteria

- `openspec validate cash-limit-orders-and-history` passes.
- Every requirement matches the current session, wallet, and screen behavior.
- No requirement claims a capability the app does not have.
