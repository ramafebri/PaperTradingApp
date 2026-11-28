# Proposal: Trades Tape on the Market Screen

## Why

The Market screen shows the order book but not what is actually trading. A trader watching a market buy streaming in needs the print tape — time, price and amount of the aggressor trades — to judge whether a move has real participation behind it, exactly as the reference exchange UI does.

The data is already streaming. `BinanceTradeStreamSource` subscribes to `btcusdt@aggTrade`, and `BinanceAggTradeParser` validates and deduplicates it, but the session store keeps only the price: `TradeTick` drops the traded quantity and the aggressor side, and the UI has nowhere to render either. This is a presentation gap, not a data gap.

`aggTrade` is the right stream and `@trade` is not: one aggregate print per taker order at one price is what a tape shows, it arrives at a fraction of the message rate, and its `a` ids are what the parser already deduplicates on.

## What Changes

- Add `quantity` (payload `q`, base BTC) and `isBuyerMaker` (payload `m`) to `TradeTick`, plus derived `quoteAmount` (`price × quantity`) and `takerSide` (`m = true` means the taker sold). No default values, so every construction site must state them.
- Validate both fields at the parser boundary: `q` must parse and be positive, `m` must be a JSON boolean. A malformed frame is dropped; the stream survives.
- Keep the newest `AppUiState.TRADE_TAPE_LIMIT` (20) prints in `AppUiState.recentTrades`, newest first, appended outside the `lastKlineSnapshot` branch so a background tick that fills a limit order still reaches the tape.
- Track `AppUiState.tradesConnected` from `TradeUpdate.Connected` / `TradeUpdate.Disconnected`.
- Clear the tape on disconnect. The tape only ever shows rows from the trade stream session that is live now; a reconnect starts an empty tape that refills within a second.
- Replace the `Order Book` heading on the Android Market screen with a two-tab `PrimaryTabRow` (`Order Book`, `Trades`), selection saved with `rememberSaveable`. The Order Book tab renders the existing panel unchanged.
- Add `ui/shared/TradeTape.kt`: header `Time | Price (USD) | Amount (USD)`, one row per print, price tinted by the aggressor side, amounts grouped to two decimals, exactly `depth` rows tall with placeholders for missing prints so switching tabs cannot shift the page.
- Extract the shared row typography (`PanelStyles.kt`) out of `OrderBook.kt` and the clock formatter (`Formatting.kt`) out of `HistoryScreen.kt`, so both panels and both timestamp renderers use one metric and one format.
- Add a `Waiting for live trades…` caption above the rows while the stream is down. It is worded for both a cold start and a reconnect, because the store cannot tell them apart: the tape is empty and the flag false in both cases.

## Decisions

| Decision | Choice | Why |
| --- | --- | --- |
| Amount column | USD quote (`quoteAmount`) | Matches the reference tape and reads directly against the price; base BTC already appears in the order book. |
| Reconnect | Clear the tape | The tape then never mixes sessions or days, so `HH:mm:ss` alone is unambiguous, and no row can look live while the feed is down. |
| Switcher | `PrimaryTabRow` | Material tab semantics, sliding indicator and `Role.Tab` for accessibility, full content width, no experimental API. |

## Out of Scope

- `btcusdt@trade` or any second WebSocket subscription. `aggTrade` already carries everything a tape shows.
- A scrolling tape, historical trades from `GET /api/v3/aggTrades`, or tap-to-filter rows.
- The same switcher on the Trade screen; its stacked order book stays as it is.
- Persistence. The tape is in-memory, so it is empty after process death and no `.sq`/`.sqm`/schema snapshot changes exist for it.
- Order-book depth shading, cumulative totals, or spread figures.
- iOS. `ContentView.swift` renders neither a market screen nor an order book, so there is nothing to keep in parity; the new `TradeTick` fields merely export through the framework.

## Success Criteria

- The Market screen switches between Order Book and Trades without moving the page, reloading data, or resetting the chart, and the choice survives rotation.
- A live print appears at the top of the tape within a second with its exchange time, price and USD amount; price tint follows the taker side.
- With no prints yet, or fewer than `depth`, the tape keeps its exact height with placeholder rows and never collapses.
- Losing the stream empties the tape and shows `Waiting for live trades…`; reconnecting refills it, and no row from the previous session reappears.
- The tape is display-only: it reads no code path that sets `canSubmitOrder`, and no new network request, endpoint, weight or credential is introduced.
