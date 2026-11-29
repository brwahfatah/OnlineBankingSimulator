# TCP Command Protocol

## Overview

The banking system uses a simple text-based TCP protocol. Commands are sent as single lines terminated by a newline character. Responses consist of one or more lines, always ending with a line containing only `END`.

## Connection Flow

```
Client                          Server
  │                               │
  │──── TCP connect ─────────────►│
  │                               │
  │◄─── WELCOME message ─────────│
  │◄─── END ─────────────────────│
  │                               │
  │──── command ─────────────────►│
  │◄─── OK/ERROR response ───────│
  │◄─── END ─────────────────────│
  │                               │
  │──── QUIT ────────────────────►│
  │◄─── OK Goodbye! ─────────────│
  │◄─── END ─────────────────────│
  │                               │
  │──── connection closed ────────│
```

## Commands

### CREATE

Create a new bank account.

```
CREATE <name> <initial_balance>
```

**Example:**
```
>> CREATE John 500
<< OK Account created successfully
<<   Account ID : 1
<<   Name       : John
<<   Balance    : 500.00
<< END
```

### DEPOSIT

Add money to an account.

```
DEPOSIT <account_id> <amount>
```

**Example:**
```
>> DEPOSIT 1 200
<< OK Deposit successful
<<   Transaction ID : 2
<<   Amount         : +200.00
<<   New Balance    : 700.00
<< END
```

### WITHDRAW

Remove money from an account.

```
WITHDRAW <account_id> <amount>
```

**Example:**
```
>> WITHDRAW 1 100
<< OK Withdrawal successful
<<   Transaction ID : 3
<<   Amount         : -100.00
<<   New Balance    : 600.00
<< END
```

### TRANSFER

Move money between two accounts atomically.

```
TRANSFER <from_account_id> <to_account_id> <amount>
```

**Example:**
```
>> TRANSFER 1 2 50
<< OK Transfer successful
<<   Transaction ID    : 4
<<   Amount            : 50.00
<<   Sender Balance    : 550.00
<<   Receiver Balance  : 50.00
<< END
```

### BALANCE

Check the current balance of an account.

```
BALANCE <account_id>
```

**Example:**
```
>> BALANCE 1
<< OK Account Balance
<<   Account ID : 1
<<   Name       : John
<<   Balance    : 550.00
<< END
```

### HISTORY

View the transaction history for an account.

```
HISTORY <account_id>
```

**Example:**
```
>> HISTORY 1
<< OK Transaction History
<< Transaction History for John (Account #1)
<<   Current Balance: 550.00
<<   ───────────────────────────────────────────────
<<   TXN#4  TRANSFER  50.00  Account#1 → Account#2  [2026-11-29 15:30:00]
<<   TXN#3  WITHDRAW  -100.00  ← Account#1  [2026-11-29 15:29:00]
<<   TXN#2  DEPOSIT   +200.00  → Account#1  [2026-11-29 15:28:00]
<<   TXN#1  DEPOSIT   +500.00  → Account#1  [2026-11-29 15:27:00]
<<   ───────────────────────────────────────────────
<<   Total transactions: 4
<< END
```

### QUIT

Disconnect from the server.

```
>> QUIT
<< OK Goodbye!
<< END
```

## Response Format

Every response follows this pattern:

```
STATUS message
[optional detail lines]
END
```

Where `STATUS` is either:
- `OK` — command succeeded
- `ERROR` — command failed

The `END` marker on its own line signals the end of the response, allowing the client to know when to stop reading.

## Error Examples

```
>> WITHDRAW 1 999999
<< ERROR Insufficient funds: balance is 550.00, tried to withdraw 999999.00
<< END

>> BALANCE 999
<< ERROR Account not found: 999
<< END

>> DEPOSIT 1 -50
<< ERROR Deposit amount must be greater than zero
<< END

>> INVALIDCMD
<< ERROR Unknown command: INVALIDCMD
<< END
```

## Design Notes

- Commands are case-insensitive (CREATE, create, Create all work)
- Account IDs are positive integers assigned by the server
- Amounts can be integers or decimals (e.g., `100` or `100.50`)
- All amounts are displayed with exactly two decimal places
- The protocol is stateless — each command is self-contained
