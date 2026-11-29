# TradeScreen Redesign Plan

## Context

The current `TradeScreen.kt` is a basic single-column form. The target design (from reference images) is a professional crypto trading interface with a two-column layout: order form on the left, order book on the right, plus a bottom section for open orders. The redesign must preserve all existing trade logic (dispatch intents, state management, validation).

## Approach

Redesign `TradeScreen.kt` in-place as a single file with private composable functions for each UI section. No changes to shared logic (`AppUiState`, `AppIntent`, `TradingSessionStore`, `TradeMath`). The screen will use a dark theme matching the reference images (colors already exist in `Theme.kt`).

## Key Changes

### 1. Buy/Sell Toggle (Segmented Control)
- Replace `FilterChip` row with a custom segmented control
- Two equal-width buttons in a `Row` with rounded corners
- Buy: green background (`BuyGreen`) when selected, dark surface when not
- Sell: red background (`SellRed`) when selected, dark surface when not
- Dispatches `AppIntent.SelectSide` on tap (same as current)

### 2. Order Type Selector (Bottom Sheet)
- A dropdown-style button showing "Market" with an info icon and dropdown arrow
- On tap, opens a `ModalBottomSheet` with two options: "Limit" and "Market"
- Only "Market" is selectable (checkmark); "Limit" is shown but disabled/greyed out
- Local state (`rememberSaveable`) controls sheet visibility
- No new intent needed — purely UI-level

### 3. Amount/Total Input
- `OutlinedTextField` with label that changes: "Total (USD)" for Buy, "Amount (BTC)" for Sell
- Currency label shown as trailing text ("USD" or "BTC")
- Keeps existing `state.amountInput`, `AppIntent.AmountChanged`, `state.inputError`, and keyboard type
- Styled with dark surface background

### 4. Percentage Buttons (25%, 50%, 75%, 100%)
- Row of 4 equal-width text buttons replacing the current `FilterChip` presets
- Labels: "25%", "50%", "75%", "100%" (mapped from `AmountPreset` entries)
- Dispatches `AppIntent.ApplyPreset` on tap (same as current)

### 5. Available Balance
- Simple label + value row: "Available" on left, balance on right
- Shows USD balance for Buy, BTC balance for Sell
- Uses `TradeMath.displayUsd` / `TradeMath.displayBtc` for formatting
- No "+" button, no "Max Buy/Sell", no "Est. Fee" — simplified per request

### 6. Buy/Sell Action Button
- Full-width button with rounded corners
- Green (`BuyGreen`) for Buy, Red (`SellRed`) for Sell
- Text: "Buy BTC" / "Sell BTC" (or "Submitting…" when submitting)
- Keeps existing `state.canSubmitOrder` for enabled state and `AppIntent.SubmitOrder` dispatch

### 7. Simple Order Book (Right Panel)
- Occupies right ~40% of screen width in a `Row` layout
- Header: "Price" | "Amount" column labels
- 5 fake ask rows (red prices) above current price
- Current price highlighted in center (large, colored red/green based on side)
- 5 fake bid rows (green prices) below current price
- Uses `state.latestPrice` for the center price; generates plausible-looking mock data around it
- No interactivity — display only

### 8. Bottom Tab Bar (Open Orders)
- Simple tab row at bottom with a single tab: "Open Orders (0)"
- Yellow underline indicator on active tab
- No functionality — visual only per request

### 9. Empty State
- Below the tab bar, centered
- Shows "Available Funds: X.XX USD" (or BTC) based on wallet balance
- Subtitle: "Transfer funds to your Spot wallet to trade"
- Only visible when wallet balance is zero for the relevant currency

### Layout Structure
```
Column (fillMaxSize, dark background)
├── Row (weight 1f)
│   ├── Column (weight 0.6f) — Left: Order Form
│   │   ├── Buy/Sell Toggle
│   │   ├── Order Type Selector
│   │   ├── Amount Input
│   │   ├── Percentage Buttons
│   │   ├── Available Balance
│   │   ├── Spacer
│   │   └── Buy/Sell Button
│   └── Column (weight 0.4f) — Right: Order Book
│       ├── Column headers
│       ├── Ask rows (red)
│       ├── Current price
│       └── Bid rows (green)
├── Divider
├── Tab Bar ("Open Orders (0)")
└── Empty State (if zero balance)
```

### Feedback Messages
- Keep `StatusBanner` for `state.message` and `state.lastFill` — positioned above the action button
- Keep `DisposableEffect` for `AppIntent.DismissTradeFeedback` on dispose

## Files to Modify

| File | Change |
|---|---|
| `app/src/androidMain/kotlin/org/trading/project/ui/trade/TradeScreen.kt` | Complete rewrite of UI layout |

No other files need changes. All state, intents, and logic remain untouched.

## Verification

1. Build: `./gradlew :app:compileDebugKotlin` — must compile without errors
2. Visual check: Layout matches reference images (two-column, dark theme, correct colors)
3. Behavior: Buy/Sell toggle switches side, amount input validates, presets fill amount, submit button dispatches order
