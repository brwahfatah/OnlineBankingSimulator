# Testing Guide

## Running All Tests

```bash
mvn test
```

## Test Classes and What They Verify

### DatabaseLayerTest (12 tests)

Tests the raw data-access layer without business logic.

| Test | Verifies |
|------|----------|
| `createAccount_shouldReturnAccountWithGeneratedId` | Account creation with auto-increment ID |
| `findById_shouldReturnExistingAccount` | Account lookup by ID |
| `findById_shouldReturnEmptyForNonexistent` | Graceful handling of missing accounts |
| `createSecondAccount_shouldAutoIncrementId` | Sequential ID generation |
| `findAll_shouldReturnAllAccounts` | Listing all accounts |
| `updateBalance_shouldPersistNewBalance` | Balance updates via JDBC transactions |
| `recordTransaction_shouldPersistAndReturnId` | Transaction insertion |
| `recordTransferTransaction_shouldPersistBothAccounts` | Transfer transaction recording |
| `findByAccountId_shouldReturnRelevantTransactions` | History query |
| `findByAccountId_shouldReturnTransferForBothParties` | Transfer appears for both accounts |
| `dataShouldSurviveDatabaseRestart` | Persistence across DB close and reopen |
| `moneyShouldNotLosePrecision` | BigDecimal round-trip precision |

### BankingServiceTest (26 tests)

Tests the business logic layer including validation.

| Category | Tests | Verifies |
|----------|-------|----------|
| Account creation | 5 | Valid creation, zero balance, negative balance rejection, empty/blank name rejection |
| Deposit | 4 | Valid deposit, zero/negative rejection, nonexistent account |
| Withdrawal | 5 | Valid withdrawal, insufficient funds, zero amount, exact balance, nonexistent account |
| Balance | 2 | Existing account lookup, nonexistent account error |
| Transfer | 7 | Valid transfer, insufficient funds, self-transfer, nonexistent accounts, zero amount, rollback preservation |
| History | 2 | History retrieval, nonexistent account |
| Precision | 1 | BigDecimal precision (0.10 + 0.20 = 0.30) |

### TransactionAtomicityTest (15 tests)

Focuses specifically on transfer atomicity and money conservation.

| Category | Tests | Verifies |
|----------|-------|----------|
| Money conservation | 4 | Initial total, post-transfer total, failed-transfer total, multiple transfers |
| Rollback | 3 | Sender unchanged on failure, receiver unchanged, nonexistent destination rollback |
| History integrity | 4 | Transfers in history, failed transfers excluded, transfer visible to both parties, timestamps |
| Edge cases | 4 | Exact balance transfer, negative amount rejection, self-transfer, small amount precision |

### ConcurrencyTest (4 tests)

Stress tests with 10 threads × 50 operations each.

| Test | Setup | Verifies |
|------|-------|----------|
| `concurrentDeposits` | 10 threads deposit $10 each, 50 times | Final balance = $5000 exactly |
| `concurrentWithdrawals` | 10 threads withdraw $10 from $2500 | Exactly 250 succeed, balance = $0, never negative |
| `concurrentTransfers` | 10 threads transfer $1 between two accounts | Total money conserved, no negative balances |
| `mixedConcurrentOperations` | Deposits, withdrawals, transfers mixed | No negative balances, consistency maintained |

### TcpIntegrationTest (2 tests)

End-to-end tests that start a real server and connect via TCP.

| Test | Verifies |
|------|----------|
| `fullProtocol_shouldWorkEndToEnd` | All 7 commands work over TCP, error responses correct |
| `multipleClients_shouldWorkSimultaneously` | 5 clients connect and operate concurrently |

## Expected Test Output

```
Tests run: 59, Failures: 0, Errors: 0, Skipped: 0
BUILD SUCCESS
```

## Running a Single Test Class

```bash
mvn test -Dtest=ConcurrencyTest
mvn test -Dtest=BankingServiceTest
mvn test -Dtest=TcpIntegrationTest
```

## Manual Testing

### Start the server

```bash
java -jar target/banking-server-jar-with-dependencies.jar
```

### Connect with the client

```bash
java -cp target/banking-server-jar-with-dependencies.jar com.banking.client.BankingClient
```

### Test with telnet (raw protocol)

```bash
telnet localhost 5000
CREATE John 500
DEPOSIT 1 200
BALANCE 1
QUIT
```
