# Presentation Guide

## How to Demonstrate the Project

This guide walks you through a live demo of the Online Banking Transaction Simulator.

### Pre-Demo Setup

1. Build the project:
   ```bash
   mvn clean package
   ```

2. Delete any existing database (for a clean demo):
   ```bash
   del banking.db
   ```

### Demo Script (5-10 minutes)

#### Part 1: Start the Server (1 minute)

Open **Terminal 1** (the server):

```bash
java -jar target/banking-server-jar-with-dependencies.jar
```

**What to point out:**
- The professional banner displays
- The server shows it's listening on port 5000
- The SQLite database is created automatically

#### Part 2: Connect a Client (1 minute)

Open **Terminal 2** (first client):

```bash
java -cp target/banking-server-jar-with-dependencies.jar com.banking.client.BankingClient
```

**What to point out:**
- The client connects and shows a menu
- The server log shows the new connection

#### Part 3: Basic Operations (2 minutes)

In the client terminal, type:

```
CREATE John 500
CREATE Jane 1000
DEPOSIT 1 200
BALANCE 1
WITHDRAW 1 100
TRANSFER 1 2 50
HISTORY 1
```

**What to point out:**
- Each operation returns a transaction ID
- Balances update correctly
- History shows all operations in reverse chronological order
- The server logs every command

#### Part 4: Error Handling (1 minute)

```
WITHDRAW 1 999999
BALANCE 999
DEPOSIT 1 -50
TRANSFER 1 1 10
```

**What to point out:**
- Insufficient funds error
- Account not found error
- Negative amount rejection
- Self-transfer rejection

#### Part 5: Multiple Simultaneous Clients (2 minutes)

Open **Terminal 3** (second client):

```bash
java -cp target/banking-server-jar-with-dependencies.jar com.banking.client.BankingClient
```

In Terminal 3:
```
BALANCE 1
DEPOSIT 1 100
```

Switch to Terminal 2:
```
BALANCE 1
```

**What to point out:**
- Both clients see the same account data
- Changes made by one client are immediately visible to the other
- The server log shows operations from both clients with their client IDs

#### Part 6: Persistence (1 minute)

1. Type `QUIT` in both clients
2. Stop the server (Ctrl+C)
3. Restart the server
4. Connect a new client
5. Run `BALANCE 1` — the data is still there

**What to point out:**
- Data survives server restart
- The SQLite database file persists on disk

#### Part 7: Run Automated Tests (1 minute)

```bash
mvn test
```

**What to point out:**
- 59 tests pass
- Including concurrency stress tests (10 threads, 500 operations)
- Including TCP integration tests

### Key Talking Points

1. **Architecture:** Layered design — model, database, service, protocol, server, client
2. **Thread safety:** Synchronized access to SQLite, atomic JDBC transactions
3. **Money precision:** BigDecimal, not double — `0.10 + 0.20 = 0.30` exactly
4. **Error handling:** Custom BankingException, meaningful error messages
5. **Testing:** Unit, integration, concurrency, and end-to-end tests
