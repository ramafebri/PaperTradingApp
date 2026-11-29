# Database Schema Proposal: Live-Data Paper Trading

## Purpose

This proposal translates the existing OpenSpec into a SQLDelight schema for the single-user, single-wallet BTC/USD simulator. It covers durable balances, average-cost accounting, idempotent trade commits, trade history, and cached candles. It does not add accounts, real orders, wallet reset, or persistent live-trading eligibility.

## Design decisions

- Use one `wallet` row with fixed ID `1`. USD and BTC balances share the row because every fill changes them together.
- Store `remaining_cost_basis` and cumulative `realized_pnl` in the wallet and update them in the same transaction as balances and the trade row.
- Derive average entry price, unrealized PnL, and total portfolio value instead of storing them. This prevents stale or contradictory derived values.
- Use one `trade` row per committed fill. A unique local order ID provides durable idempotency; no separate order table is needed because pending/rejected orders are not fills.
- Assign a database `ledger_id` to establish deterministic commit order. Device wall-clock timestamps are for display and audit, not ledger ordering.
- Cache candles per symbol and interval. Keep cache-level refresh metadata separate so old rows retained during a later refresh do not distort the cache timestamp.
- Keep WebSocket sessions, monotonic freshness marks, connection state, and the latest executable price in memory. Never persist a `is_fresh` or `can_trade` flag.
- Store all decimal values as canonical plain strings in `TEXT` columns. Do not use `REAL`, `NUMERIC`, or SQL arithmetic for financial values.
- Store wall-clock timestamps as UTC epoch milliseconds (`Long`) and convert to/from `kotlinx.datetime.Instant` at the repository boundary.

## Proposed SQLDelight schema

The `Decimal` type below is the planned domain wrapper around `ionspin-kotlin/bignum`. Its SQLDelight column adapter must encode with `toPlainString()` and validate canonical decimal input when decoding.

```sql
import org.trading.project.Decimal;

CREATE TABLE wallet (
    id INTEGER NOT NULL PRIMARY KEY CHECK (id = 1),
    usd_balance TEXT AS Decimal NOT NULL,
    btc_balance TEXT AS Decimal NOT NULL,
    remaining_cost_basis TEXT AS Decimal NOT NULL,
    realized_pnl TEXT AS Decimal NOT NULL,
    revision INTEGER NOT NULL DEFAULT 0,
    created_at_epoch_ms INTEGER NOT NULL,
    updated_at_epoch_ms INTEGER NOT NULL
);

CREATE TABLE trade (
    ledger_id INTEGER NOT NULL PRIMARY KEY AUTOINCREMENT,
    local_order_id TEXT NOT NULL UNIQUE,
    wallet_id INTEGER NOT NULL DEFAULT 1,
    side TEXT NOT NULL CHECK (side IN ('BUY', 'SELL')),
    execution_price TEXT AS Decimal NOT NULL,
    btc_quantity TEXT AS Decimal NOT NULL,
    usd_amount TEXT AS Decimal NOT NULL,
    fee_usd TEXT AS Decimal NOT NULL DEFAULT '0' CHECK (fee_usd = '0'),
    price_source_at_epoch_ms INTEGER NOT NULL,
    price_received_at_epoch_ms INTEGER NOT NULL,
    recorded_at_epoch_ms INTEGER NOT NULL,
    FOREIGN KEY (wallet_id) REFERENCES wallet(id) ON DELETE RESTRICT
);

CREATE TABLE candle_cache (
    symbol TEXT NOT NULL CHECK (symbol = 'BTCUSDT'),
    interval_code TEXT NOT NULL CHECK (
        interval_code IN ('1m', '15m', '1h', '1d')
    ),
    last_cache_write_at_epoch_ms INTEGER NOT NULL,
    last_rest_refresh_at_epoch_ms INTEGER,
    PRIMARY KEY (symbol, interval_code)
);

CREATE TABLE candle (
    symbol TEXT NOT NULL,
    interval_code TEXT NOT NULL,
    open_time_epoch_ms INTEGER NOT NULL,
    close_time_epoch_ms INTEGER NOT NULL,
    open_price TEXT AS Decimal NOT NULL,
    high_price TEXT AS Decimal NOT NULL,
    low_price TEXT AS Decimal NOT NULL,
    close_price TEXT AS Decimal NOT NULL,
    base_asset_volume TEXT AS Decimal NOT NULL,
    PRIMARY KEY (symbol, interval_code, open_time_epoch_ms),
    FOREIGN KEY (symbol, interval_code)
        REFERENCES candle_cache(symbol, interval_code)
        ON DELETE CASCADE,
    CHECK (close_time_epoch_ms > open_time_epoch_ms)
);

CREATE TRIGGER trade_append_only_update
BEFORE UPDATE ON trade
BEGIN
    SELECT RAISE(ABORT, 'trade ledger is append-only');
END;

CREATE TRIGGER trade_append_only_delete
BEFORE DELETE ON trade
BEGIN
    SELECT RAISE(ABORT, 'trade ledger is append-only');
END;
```

`last_rest_refresh_at_epoch_ms` is nullable until the first successful REST refresh. `last_cache_write_at_epoch_ms` also covers validated one-minute WebSocket candle writes. A WebSocket write must not advance the REST refresh timestamp, and a one-minute event must never be written to another interval.

The triggers enforce the append-only contract below the repository layer. A future migration that rebuilds `trade` must deliberately drop and recreate them while preserving every row.

## Table responsibilities

| Table | Purpose | Important fields |
|---|---|---|
| `wallet` | Current balances and durable average-cost accounting inputs | `usd_balance`, `btc_balance`, `remaining_cost_basis`, `realized_pnl`, `revision` |
| `trade` | Immutable, idempotent record of committed fills | `local_order_id`, `side`, execution values, source/receive/record timestamps |
| `candle_cache` | Freshness and update metadata for one symbol/interval series | `last_cache_write_at_epoch_ms`, `last_rest_refresh_at_epoch_ms` |
| `candle` | Cached OHLCV rows, upserted by candle open time | Composite candle key, OHLC prices, close time, volume |

SQLDelight should own the database schema version through its normal migration metadata. `wallet.revision` is a state revision, not a schema version; it starts at zero and increments once per committed fill.

## Initialization

Run initialization on every launch with an insert-only-if-absent operation:

```sql
INSERT OR IGNORE INTO wallet (
    id,
    usd_balance,
    btc_balance,
    remaining_cost_basis,
    realized_pnl,
    revision,
    created_at_epoch_ms,
    updated_at_epoch_ms
) VALUES (
    1,
    '10000',
    '0',
    '0',
    '0',
    0,
    :nowEpochMs,
    :nowEpochMs
);
```

Do not use an upsert that updates an existing row. A restart must preserve every balance and accounting value.

## Atomic and idempotent trade commit

Use one SQLDelight transaction with a result and serialize submissions within the app:

1. Read `trade` by `local_order_id`. If it exists, return that committed fill without changing the wallet.
2. Read wallet revision `R` and validate the order against the current balances and the in-memory eligible price snapshot.
3. Calculate all new decimal values in Kotlin, including quantity, cost basis, and realized PnL.
4. Insert the trade with its unique `local_order_id`.
5. Update the singleton wallet using `WHERE id = 1 AND revision = R`, setting both balances, both accounting fields, `revision = R + 1`, and `updated_at_epoch_ms`.
6. Require exactly one wallet row to change; otherwise roll back. Any insert, constraint, or wallet-update failure rolls back the entire transaction.

The unique constraint remains the final database backstop against duplicate fills. Do not use `INSERT OR IGNORE` for a trade because it could hide constraint failures other than a duplicate order ID.

For a buy:

- `usd_balance -= usd_amount`
- `btc_balance += btc_quantity`
- `remaining_cost_basis += usd_amount`

For a sell, using pre-sale BTC balance `B`, remaining cost basis `C`, sold quantity `Q`, and proceeds `A`:

- `cost_basis_relieved = truncate34((C * Q) / B)`
- `realized_pnl += A - cost_basis_relieved`
- `remaining_cost_basis = C - cost_basis_relieved`
- `usd_balance += A`
- `btc_balance = B - Q`

All domain divisions, including order quantity, direct cost-basis allocation, and derived average entry, use 34 significant digits with `TOWARDS_ZERO` rounding at the divide call site. Multiplication before cost-basis allocation uses unlimited precision. Do not calculate relief through a rounded average-entry intermediate. Unrealized PnL is derived as `btc_balance * price - remaining_cost_basis`, avoiding propagation of average-entry rounding.

A partial sell introduces no new acquisition price. Derived average entry is conceptually unchanged but may differ by a representable rounding unit; exact results follow the formulas above. If the resulting BTC balance is exactly zero, explicitly set `remaining_cost_basis` to zero. A Max sell may leave positive BTC dust, in which case the remaining cost basis and average entry continue to represent that residual position.

## Queries and ordering

- Observe the wallet by fixed ID `1`.
- Read the newest ledger page with `ORDER BY ledger_id DESC LIMIT :limit`.
- Paginate older trades with `WHERE ledger_id < :lastSeenLedgerId`; avoid offset pagination and wall-clock ordering.
- Query candles by `(symbol, interval_code)` and ascending `open_time_epoch_ms` for chart rendering.
- When selecting only the latest bounded chart window, select descending with a limit and then return the rows in ascending order.
- Upsert candles using their composite primary key. Refresh each symbol/interval series and its metadata in one transaction, then prune only that series to the configured retention limit.

Enable SQLite foreign keys for every connection. Financial validation—canonical decimal form, finite values, positive prices and quantities, sufficient balances, and valid OHLC relationships—belongs in the validated mapper/trading engine because SQLite comparisons on `TEXT` are not exact decimal arithmetic.

## Values intentionally not persisted

- WebSocket connection/session identity and monotonic `TimeMark` values.
- Price freshness, foreground eligibility, execution locks, and in-flight transaction state. A review's `local_order_id` may be retained in saved UI state; pending orders are not database rows, while committed fills remain durable under that identifier.
- Average entry price, unrealized PnL, total portfolio value, and cached portfolio valuations.
- Selected chart interval or other UI state, unless a separate product requirement later asks for preference persistence.

After process restart, restore the wallet and ledger independently of network state. Trading remains disabled until a new WebSocket session supplies an eligible tick.

## Migration and verification expectations

- Keep the initial schema in `.sq` files and apply every later change through a versioned `.sqm` migration.
- Migrations must preserve wallet balances, accounting inputs, all ledger IDs/order IDs, and candle history where compatible.
- Verify first-launch initialization and non-destructive repeated initialization.
- Verify buy/sell balance and accounting round trips using exact decimals.
- Verify duplicate order IDs return the original fill without changing balances or revision.
- Force failures after each transaction step and verify that wallet and trade changes either both exist or neither exists.
- Verify ledger pagination order, candle upsert/order/cache metadata, migration recovery, and foreign-key behavior on the actual Android SQLite driver.
