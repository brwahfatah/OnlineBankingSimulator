# Project Architecture

## Layered Architecture

The system follows a strict layered architecture where each layer only communicates with the layer directly below it.

```
┌─────────────────────────────────────────────────────────────────┐
│                      CLIENT LAYER                               │
│  BankingClient.java — connects via TCP, displays menu,          │
│  sends commands, receives and formats responses                 │
└──────────────────────────┬──────────────────────────────────────┘
                           │ TCP/IP (text protocol)
┌──────────────────────────▼──────────────────────────────────────┐
│                      SERVER LAYER                               │
│  BankingServer.java — ServerSocket, accepts connections         │
│  ClientHandler.java — one per client, runs in thread pool       │
└──────────────────────────┬──────────────────────────────────────┘
                           │
┌──────────────────────────▼──────────────────────────────────────┐
│                      PROTOCOL LAYER                             │
│  CommandParser.java — parses text commands, dispatches          │
│  Response.java — formats OK/ERROR responses                     │
└──────────────────────────┬──────────────────────────────────────┘
                           │
┌──────────────────────────▼──────────────────────────────────────┐
│                      SERVICE LAYER                              │
│  BankingService.java — business logic, validation, atomic       │
│  operations, synchronised database access                       │
└──────────────────────────┬──────────────────────────────────────┘
                           │
┌──────────────────────────▼──────────────────────────────────────┐
│                      DATA ACCESS LAYER                          │
│  AccountRepository.java — Account CRUD                          │
│  TransactionRepository.java — Transaction recording/queries     │
└──────────────────────────┬──────────────────────────────────────┘
                           │ JDBC
┌──────────────────────────▼──────────────────────────────────────┐
│                      DATABASE LAYER                             │
│  DatabaseManager.java — connection lifecycle, table creation    │
│  SQLite database file (banking.db)                              │
└─────────────────────────────────────────────────────────────────┘
```

## Key Design Decisions

### 1. Single SQLite Connection with Synchronised Access

SQLite supports only one writer at a time. Rather than using a connection pool (which would cause "database is locked" errors), we use a single connection and synchronise all write operations through the `DatabaseManager` instance's monitor lock. This is simpler and correct for SQLite.

### 2. BigDecimal for Money

All monetary values are represented as `BigDecimal` in Java and stored as `TEXT` in SQLite. This avoids floating-point precision errors (e.g., `0.1 + 0.2 ≠ 0.3` with IEEE 754 doubles).

### 3. Atomic Database Transactions

Every banking operation that modifies data uses a JDBC transaction (`setAutoCommit(false)` → operations → `commit()` or `rollback()`). Transfers debit and credit atomically — if either fails, the entire operation rolls back.

### 4. Thread Pool (ExecutorService)

The server uses `Executors.newCachedThreadPool()` to manage client handler threads. This creates threads on demand and reuses idle ones, which is efficient for varying numbers of clients.

### 5. Separation of Concerns

- **Model classes** know nothing about databases or networking
- **Repositories** know SQL but not business rules
- **BankingService** knows business rules but not how to parse commands
- **CommandParser** bridges the protocol to the service
- **ClientHandler** bridges the network to the parser

## Concurrency Model

```
Client A ──TCP──► ClientHandler A (Thread 1) ──┐
Client B ──TCP──► ClientHandler B (Thread 2) ──┤
Client C ──TCP──► ClientHandler C (Thread 3) ──┘
                                                │
                              synchronized(db) ──▼── BankingService
                                                     │
                                                     ▼
                                                 SQLite DB
                                              (single connection)
```

All write operations acquire the same lock (the `DatabaseManager` instance), so writes are serialised. Reads (BALANCE, HISTORY) also acquire the lock for consistency but execute quickly. WAL mode allows reads to proceed without blocking other reads.

## Package Responsibilities

| Package | Responsibility |
|---------|---------------|
| `com.banking.server` | TCP networking, threading |
| `com.banking.client` | User interface, server communication |
| `com.banking.service` | Business logic, validation, coordination |
| `com.banking.database` | JDBC operations, connection management |
| `com.banking.model` | Data objects (Account, Transaction) |
| `com.banking.protocol` | Command parsing, response formatting |
| `com.banking.exception` | Custom exception types |
| `com.banking.util` | Shared utilities (money formatting) |
