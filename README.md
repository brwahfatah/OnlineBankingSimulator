# Online Banking Transaction Simulator

A multithreaded TCP banking server with SQLite persistence, built as an Advanced Computer Programming university project.

## Features

- **Concurrent TCP server** — multiple clients connect and operate simultaneously
- **Atomic transactions** — transfers either fully complete or fully roll back
- **SQLite persistence** — data survives server restarts
- **BigDecimal precision** — no floating-point rounding errors on money
- **Comprehensive validation** — rejects invalid inputs, negative amounts, insufficient funds
- **Professional console client** — menu-driven interface with formatted output

## Requirements

- Java 21 or later
- Apache Maven 3.9+ (for building)

## Quick Start

### Build

```bash
mvn clean package
```

### Start the Server

```bash
java -jar target/banking-server-jar-with-dependencies.jar [port]
```

Default port: `5000`. The SQLite database file (`banking.db`) is created in the working directory.

### Start a Client

```bash
java -cp target/banking-server-jar-with-dependencies.jar com.banking.client.BankingClient [host] [port]
```

Defaults: `localhost` `5000`

### Run Tests

```bash
mvn test
```

This runs 59 automated tests covering:
- Database layer operations
- Banking service business logic
- Transaction atomicity and rollback
- Concurrency stress tests (10 threads × 50 operations)
- TCP integration tests (server + multiple clients)

## Supported Commands

| Command | Syntax | Description |
|---------|--------|-------------|
| CREATE | `CREATE <name> <balance>` | Create a new account |
| DEPOSIT | `DEPOSIT <id> <amount>` | Deposit money |
| WITHDRAW | `WITHDRAW <id> <amount>` | Withdraw money |
| TRANSFER | `TRANSFER <from> <to> <amount>` | Transfer between accounts |
| BALANCE | `BALANCE <id>` | Check account balance |
| HISTORY | `HISTORY <id>` | View transaction history |
| QUIT | `QUIT` | Disconnect from server |

## Project Structure

```
src/main/java/com/banking/
├── server/
│   ├── BankingServer.java      ← TCP server entry point
│   └── ClientHandler.java      ← Handles one client connection
├── client/
│   └── BankingClient.java      ← Console client entry point
├── service/
│   └── BankingService.java     ← Business logic and validation
├── database/
│   ├── DatabaseManager.java    ← SQLite connection management
│   ├── AccountRepository.java  ← Account CRUD operations
│   └── TransactionRepository.java ← Transaction recording/queries
├── model/
│   ├── Account.java            ← Account data model
│   └── Transaction.java        ← Transaction data model
├── protocol/
│   ├── CommandParser.java      ← TCP command parsing
│   └── Response.java           ← Response formatting
├── exception/
│   └── BankingException.java   ← Custom banking exception
└── util/
    └── MoneyUtils.java         ← BigDecimal money utilities

src/test/java/com/banking/
├── DatabaseLayerTest.java      ← Database persistence tests
├── BankingServiceTest.java     ← Business logic tests
├── TransactionAtomicityTest.java ← Atomicity and rollback tests
├── ConcurrencyTest.java        ← Multi-threaded stress tests
└── TcpIntegrationTest.java     ← End-to-end TCP tests
```

## Architecture

See [PROJECT_ARCHITECTURE.md](PROJECT_ARCHITECTURE.md) for the full layered architecture diagram and explanation.

## Documentation

- [PROJECT_ARCHITECTURE.md](PROJECT_ARCHITECTURE.md) — System architecture
- [DATABASE_DESIGN.md](DATABASE_DESIGN.md) — Database schema and design decisions
- [COMMAND_PROTOCOL.md](COMMAND_PROTOCOL.md) — TCP protocol specification
- [TESTING_GUIDE.md](TESTING_GUIDE.md) — How to run and understand tests
- [PRESENTATION_GUIDE.md](PRESENTATION_GUIDE.md) — How to demonstrate the project
- [VIVA_QUESTIONS.md](VIVA_QUESTIONS.md) — Possible viva questions and answers

## Technology Stack

- **Java 21** — Language
- **JDBC + SQLite** — Database
- **TCP Sockets** — Networking
- **ExecutorService** — Thread pool
- **JUnit 5** — Testing
- **Maven** — Build tool
