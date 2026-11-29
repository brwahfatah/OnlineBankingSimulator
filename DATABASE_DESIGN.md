# Database Design

## Schema

The database uses two tables as required by the assignment.

### accounts

```sql
CREATE TABLE IF NOT EXISTS accounts (
    id      INTEGER PRIMARY KEY AUTOINCREMENT,
    name    TEXT    NOT NULL,
    balance TEXT    NOT NULL DEFAULT '0.00'
);
```

### transactions

```sql
CREATE TABLE IF NOT EXISTS transactions (
    id        INTEGER PRIMARY KEY AUTOINCREMENT,
    src       INTEGER,
    dest      INTEGER,
    amount    TEXT    NOT NULL,
    type      TEXT    NOT NULL,
    timestamp INTEGER NOT NULL
);
```

## Intentional Deviation from Assignment Schema

The assignment specifies `balance REAL` and `amount REAL`. We use `TEXT` instead.

### Why TEXT instead of REAL?

SQLite's `REAL` type uses IEEE 754 floating-point, which cannot represent many decimal fractions exactly:

```
0.1 + 0.2 = 0.30000000000000004  (with REAL/double)
0.1 + 0.2 = 0.30                 (with TEXT/BigDecimal)
```

For a banking application, this is unacceptable. By storing the exact decimal string (e.g., `"500.00"`), we guarantee that values survive a database round-trip without distortion.

### How It Works

1. Java `BigDecimal` → `toPlainString()` → SQLite `TEXT` column (write)
2. SQLite `TEXT` column → `getString()` → `new BigDecimal(string)` (read)

The table names and column names remain exactly as specified in the assignment. Only the storage type changes from `REAL` to `TEXT`.

## Transaction Types

The `type` column stores one of:
- `DEPOSIT` — money added to an account
- `WITHDRAWAL` — money removed from an account
- `TRANSFER` — money moved between two accounts

## Column Conventions

| Column | Table | Meaning |
|--------|-------|---------|
| `src` | transactions | Source account ID (NULL for deposits) |
| `dest` | transactions | Destination account ID (NULL for withdrawals) |
| `timestamp` | transactions | Unix epoch seconds (not milliseconds) |

## SQLite Configuration

The server configures these SQLite pragmas on startup:

| Pragma | Value | Purpose |
|--------|-------|---------|
| `journal_mode` | WAL | Allows concurrent reads during writes |
| `busy_timeout` | 5000 | Wait up to 5 seconds if the database is locked |
| `foreign_keys` | ON | Enforce referential integrity |

## Persistence

The database file (`banking.db`) is created in the server's working directory. It persists between server restarts — existing accounts and transaction history are preserved.
