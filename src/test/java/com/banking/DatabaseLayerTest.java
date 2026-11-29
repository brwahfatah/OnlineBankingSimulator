package com.banking;

import com.banking.database.AccountRepository;
import com.banking.database.DatabaseManager;
import com.banking.database.TransactionRepository;
import com.banking.model.Account;
import com.banking.model.Transaction;
import com.banking.util.MoneyUtils;

import org.junit.jupiter.api.*;

import java.io.File;
import java.math.BigDecimal;
import java.sql.Connection;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Day 1 integration test — verifies that the database layer correctly
 * persists accounts and transactions to SQLite.
 */
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class DatabaseLayerTest {

    private static final String TEST_DB = "test_banking.db";
    private static DatabaseManager db;
    private static AccountRepository accounts;
    private static TransactionRepository transactions;

    @BeforeAll
    static void setUp() throws Exception {
        new File(TEST_DB).delete(); // start clean
        db = new DatabaseManager(TEST_DB);
        db.initialise();
        accounts = new AccountRepository(db);
        transactions = new TransactionRepository(db);
    }

    @AfterAll
    static void tearDown() {
        db.shutdown();
        new File(TEST_DB).delete();
        new File(TEST_DB + "-wal").delete();
        new File(TEST_DB + "-shm").delete();
    }

    // ── Account tests ─────────────────────────────────────────────

    @Test
    @Order(1)
    void createAccount_shouldReturnAccountWithGeneratedId() throws Exception {
        Account acct = accounts.create("John", new BigDecimal("500.00"));
        assertEquals(1, acct.getId());
        assertEquals("John", acct.getName());
        assertEquals(new BigDecimal("500.00"), acct.getBalance());
    }

    @Test
    @Order(2)
    void findById_shouldReturnExistingAccount() throws Exception {
        Optional<Account> found = accounts.findById(1);
        assertTrue(found.isPresent());
        assertEquals("John", found.get().getName());
        assertEquals(new BigDecimal("500.00"), found.get().getBalance());
    }

    @Test
    @Order(3)
    void findById_shouldReturnEmptyForNonexistent() throws Exception {
        Optional<Account> found = accounts.findById(999);
        assertTrue(found.isEmpty());
    }

    @Test
    @Order(4)
    void createSecondAccount_shouldAutoIncrementId() throws Exception {
        Account acct = accounts.create("Jane", new BigDecimal("1000.00"));
        assertEquals(2, acct.getId());
        assertEquals("Jane", acct.getName());
    }

    @Test
    @Order(5)
    void findAll_shouldReturnAllAccounts() throws Exception {
        List<Account> all = accounts.findAll();
        assertEquals(2, all.size());
        assertEquals("John", all.get(0).getName());
        assertEquals("Jane", all.get(1).getName());
    }

    @Test
    @Order(6)
    void updateBalance_shouldPersistNewBalance() throws Exception {
        Connection conn = db.getConnection();
        conn.setAutoCommit(false);
        try {
            accounts.updateBalance(1, new BigDecimal("700.00"), conn);
            conn.commit();
        } catch (Exception e) {
            conn.rollback();
            throw e;
        } finally {
            conn.setAutoCommit(true);
        }

        Optional<Account> updated = accounts.findById(1);
        assertTrue(updated.isPresent());
        assertEquals(new BigDecimal("700.00"), updated.get().getBalance());
    }

    // ── Transaction tests ─────────────────────────────────────────

    @Test
    @Order(7)
    void recordTransaction_shouldPersistAndReturnId() throws Exception {
        Connection conn = db.getConnection();
        conn.setAutoCommit(false);
        try {
            int txnId = transactions.record(
                    0, 1, new BigDecimal("200.00"),
                    Transaction.Type.DEPOSIT, conn);
            conn.commit();
            assertTrue(txnId > 0, "Transaction ID should be positive");
        } catch (Exception e) {
            conn.rollback();
            throw e;
        } finally {
            conn.setAutoCommit(true);
        }
    }

    @Test
    @Order(8)
    void recordTransferTransaction_shouldPersistBothAccounts() throws Exception {
        Connection conn = db.getConnection();
        conn.setAutoCommit(false);
        try {
            int txnId = transactions.record(
                    1, 2, new BigDecimal("50.00"),
                    Transaction.Type.TRANSFER, conn);
            conn.commit();
            assertTrue(txnId > 0);
        } catch (Exception e) {
            conn.rollback();
            throw e;
        } finally {
            conn.setAutoCommit(true);
        }
    }

    @Test
    @Order(9)
    void findByAccountId_shouldReturnRelevantTransactions() throws Exception {
        List<Transaction> history = transactions.findByAccountId(1);
        assertEquals(2, history.size(), "Account 1 should have 2 transactions");
    }

    @Test
    @Order(10)
    void findByAccountId_shouldReturnTransferForBothParties() throws Exception {
        List<Transaction> acct2History = transactions.findByAccountId(2);
        assertEquals(1, acct2History.size());
        assertEquals(Transaction.Type.TRANSFER, acct2History.get(0).getType());
    }

    // ── Persistence across restart ────────────────────────────────

    @Test
    @Order(11)
    void dataShouldSurviveDatabaseRestart() throws Exception {
        db.shutdown();
        db = new DatabaseManager(TEST_DB);
        db.initialise();
        accounts = new AccountRepository(db);
        transactions = new TransactionRepository(db);

        Optional<Account> john = accounts.findById(1);
        assertTrue(john.isPresent(), "Account should survive restart");
        assertEquals("John", john.get().getName());
        assertEquals(new BigDecimal("700.00"), john.get().getBalance());

        List<Transaction> history = transactions.findByAccountId(1);
        assertEquals(2, history.size(), "Transactions should survive restart");
    }

    // ── Money precision test ──────────────────────────────────────

    @Test
    @Order(12)
    void moneyShouldNotLosePrecision() throws Exception {
        Account acct = accounts.create("Precision", MoneyUtils.parse("0.10"));
        BigDecimal balance = acct.getBalance();
        BigDecimal added = balance.add(MoneyUtils.parse("0.20"));
        assertEquals(new BigDecimal("0.30"), added,
                "0.10 + 0.20 must equal exactly 0.30 — no floating-point drift");
    }
}
