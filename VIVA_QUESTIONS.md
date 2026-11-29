# Viva Questions and Answers

## Architecture and Design

### Q: Why did you use a layered architecture?

**A:** Separation of concerns. Each layer has one job: the model holds data, the database layer handles SQL, the service layer enforces business rules, the protocol layer parses commands, and the server layer handles networking. This makes the code easier to understand, test, and modify. For example, if we changed from SQLite to PostgreSQL, only the database layer would change.

### Q: Why is the database the source of truth, not the Java objects?

**A:** The Account and Transaction objects are snapshots — they represent the state at the moment they were queried. With multiple clients modifying data concurrently, an in-memory copy can become stale instantly. By always reading from and writing to the database inside transactions, we ensure consistency. We never cache balances in Java.

### Q: Why did you create a separate BankingException class?

**A:** To distinguish business-logic errors (insufficient funds, account not found) from system errors (database failure, network error). Business errors are expected and produce meaningful messages for the user. System errors are unexpected and need different handling (logging, possibly alerting). The custom exception makes this separation explicit.

## Concurrency

### Q: How do you handle multiple clients accessing the same account?

**A:** All write operations in BankingService are synchronized on the DatabaseManager instance. This means only one thread can execute a banking operation at a time. Within that synchronized block, we use JDBC transactions (setAutoCommit(false), commit/rollback) to ensure atomicity. This prevents race conditions like two simultaneous withdrawals both reading the same balance and both succeeding.

### Q: What is a race condition? Give an example from your project.

**A:** A race condition occurs when the outcome depends on the unpredictable timing of multiple threads. Example: Account has $100. Thread A reads balance ($100), Thread B reads balance ($100). Thread A withdraws $80 (sets balance to $20). Thread B withdraws $80 (sets balance to $20 — not $-60!). Both succeed, but $160 was withdrawn from a $100 account. We prevent this by synchronizing: Thread B must wait for Thread A's transaction to complete before reading the balance.

### Q: Why use ExecutorService instead of creating threads directly?

**A:** Thread creation is expensive — it involves allocating memory for the thread stack, registering with the OS scheduler, etc. ExecutorService manages a pool of reusable threads. When a client disconnects, its thread returns to the pool rather than being destroyed. For a server with many short-lived connections, this significantly reduces overhead. We use `newCachedThreadPool()` which creates threads on demand and reuses idle ones.

### Q: What is WAL mode in SQLite and why do you use it?

**A:** WAL (Write-Ahead Logging) is a SQLite journal mode that allows concurrent readers while a write is in progress. In the default journal mode, a write transaction blocks all readers. With WAL, readers see the last committed state while a write is happening. This improves throughput for our concurrent server because BALANCE and HISTORY queries don't need to wait for deposits/withdrawals to finish.

## Database

### Q: Why do you store money as TEXT instead of REAL?

**A:** REAL uses IEEE 754 floating-point, which cannot exactly represent many decimal fractions. For example, 0.1 + 0.2 = 0.30000000000000004 in floating-point. For a banking application, every cent must be exact. By storing the BigDecimal string as TEXT (e.g., "500.00"), we ensure the value survives a database round-trip without distortion. We documented this deviation from the assignment schema in DATABASE_DESIGN.md.

### Q: What is a PreparedStatement and why is it important?

**A:** A PreparedStatement is a precompiled SQL template with placeholders (?) for values. Two reasons to use it: (1) **Security** — it prevents SQL injection attacks because values are passed separately from the SQL structure, so user input can never be interpreted as SQL code. (2) **Performance** — the database can cache the execution plan. We use PreparedStatement for every query that takes parameters.

### Q: How do you ensure a transfer is atomic?

**A:** We use a JDBC transaction: `setAutoCommit(false)` before the transfer, then debit the sender, credit the receiver, and record the transaction, all using the same Connection. If any step fails, we call `rollback()` which undoes all changes. If everything succeeds, we call `commit()`. This all-or-nothing guarantee means money is never created or destroyed during a transfer.

### Q: What happens if the server crashes mid-transfer?

**A:** If the server crashes before `commit()`, the uncommitted transaction is automatically rolled back by SQLite. The database remains in its last committed state — the transfer never happened. This is the ACID "durability" and "atomicity" guarantee. When the server restarts, it sees the database as it was before the incomplete transfer.

## Networking

### Q: How does your TCP protocol work?

**A:** It's a simple line-based text protocol. The client sends one line per command (e.g., "CREATE John 500"). The server processes it and responds with one or more lines, always ending with "END" on its own line. The status is indicated by the first word: "OK" for success, "ERROR" for failure. This "END" marker is essential — it tells the client when to stop reading and prompt for the next command.

### Q: Why TCP and not UDP?

**A:** TCP provides reliable, ordered delivery — every byte sent is guaranteed to arrive, in order, without duplicates. Banking transactions must not be lost or duplicated. UDP is unreliable: a "TRANSFER 1 2 1000" command could be lost (money disappears) or delivered twice (money doubled). TCP's overhead is negligible for this use case.

### Q: What happens if a client disconnects unexpectedly?

**A:** The ClientHandler catches the IOException when the socket breaks. It logs the disconnection and exits the run() method cleanly. The thread returns to the pool. If the client was mid-operation, the JDBC transaction either completes normally (the disconnect happened after the response was sent) or was never started (the disconnect happened before the command was processed). No partial state is left.

## Testing

### Q: How do your concurrency tests prove thread safety?

**A:** Four stress tests: (1) 10 threads each deposit $10 fifty times — the final balance must be exactly $5000. (2) 10 threads withdraw $10 from $2500 — exactly 250 succeed, balance ends at $0, never goes negative. (3) 10 threads transfer between two accounts — total money is conserved. (4) Mixed deposits, withdrawals, and transfers — no negative balances, no data corruption. If any synchronization were missing, these tests would fail intermittently.

### Q: What is the difference between a unit test and an integration test?

**A:** A unit test tests a single class or method in isolation, often using mocks for dependencies. An integration test tests multiple components working together. Our DatabaseLayerTest is an integration test (Java + SQLite), our BankingServiceTest is an integration test (service + database), and our TcpIntegrationTest is a full end-to-end test (server + network + client). We didn't mock the database because a real SQLite connection is fast and mocks could hide real database bugs — which happened before in the team.

## Java Concepts

### Q: What is BigDecimal and why use it for money?

**A:** BigDecimal is a Java class that represents exact decimal numbers of arbitrary precision. Unlike double (which uses binary floating-point), BigDecimal stores the exact decimal value. We configure it with SCALE=2 (two decimal places) and HALF_UP rounding. The MoneyUtils class centralizes these rules so every part of the application handles money the same way.

### Q: Explain try-with-resources.

**A:** Try-with-resources (`try (Resource r = ...) { }`) automatically closes the resource when the block exits, even if an exception occurs. We use it for database connections, PreparedStatements, ResultSets, and socket streams. Without it, we'd need manual finally blocks to close each resource, and forgetting one causes resource leaks — eventually the application runs out of file handles or database connections.

### Q: What does `synchronized` do?

**A:** The `synchronized` keyword ensures only one thread can execute the guarded block at a time. When Thread A enters `synchronized(db) { ... }`, Thread B must wait until Thread A exits the block. We use this to serialize all database writes through one lock, preventing concurrent access to the SQLite connection. The object in parentheses (our DatabaseManager instance) is the monitor — all blocks synchronizing on the same object share the same lock.

### Q: What is `volatile` and where do you use it?

**A:** The `volatile` keyword on `BankingServer.running` ensures that when the shutdown hook sets it to `false`, the main server loop sees the change immediately. Without `volatile`, the main thread could cache the value in a CPU register and loop forever. `volatile` guarantees visibility across threads — every read gets the latest write.
