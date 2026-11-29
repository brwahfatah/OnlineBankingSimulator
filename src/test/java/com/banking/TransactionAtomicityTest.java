package com.banking;

import com.banking.database.DatabaseManager;
import com.banking.exception.BankingException;
import com.banking.model.Account;
import com.banking.model.Transaction;
import com.banking.service.BankingService;

import org.junit.jupiter.api.*;

import java.io.File;
import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Day 3 tests — focused on atomic transfers, rollback behaviour, and
 * the conservation of money (total money in the system never changes
 * unless deposits or withdrawals occur).
 */
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class TransactionAtomicityTest {

    private static final String TEST_DB = "test_atomicity.db";
    private static DatabaseManager db;
    private static BankingService service;

    @BeforeAll
    static void setUp() throws Exception {
        new File(TEST_DB).delete();
        db = new DatabaseManager(TEST_DB);
        db.initialise();
        service = new BankingService(db);

        // Set up two accounts: Alice with 1000, Bob with 500
        service.createAccount("Alice", new BigDecimal("1000.00"));
        service.createAccount("Bob", new BigDecimal("500.00"));
    }

    @AfterAll
    static void tearDown() {
        db.shutdown();
        new File(TEST_DB).delete();
        new File(TEST_DB + "-wal").delete();
        new File(TEST_DB + "-shm").delete();
    }

    private BigDecimal totalMoney() throws BankingException {
        return service.getBalance(1).getBalance()
                .add(service.getBalance(2).getBalance());
    }

    // ── Money conservation ────────────────────────────────────────

    @Test
    @Order(1)
    void totalMoney_shouldBe1500_initially() throws Exception {
        assertEquals(new BigDecimal("1500.00"), totalMoney());
    }

    @Test
    @Order(2)
    void transfer_shouldConserveTotalMoney() throws Exception {
        service.transfer(1, 2, new BigDecimal("200.00"));
        assertEquals(new BigDecimal("1500.00"), totalMoney(),
                "Total money must be conserved after transfer");

        assertEquals(new BigDecimal("800.00"), service.getBalance(1).getBalance());
        assertEquals(new BigDecimal("700.00"), service.getBalance(2).getBalance());
    }

    @Test
    @Order(3)
    void failedTransfer_shouldConserveTotalMoney() throws Exception {
        BigDecimal beforeTotal = totalMoney();

        // Attempt transfer exceeding balance
        assertThrows(BankingException.class, () ->
                service.transfer(1, 2, new BigDecimal("5000.00")));

        assertEquals(beforeTotal, totalMoney(),
                "Total money must be unchanged after failed transfer");
    }

    @Test
    @Order(4)
    void multipleSuccessfulTransfers_shouldConserveMoney() throws Exception {
        service.transfer(2, 1, new BigDecimal("100.00"));  // Bob → Alice
        service.transfer(1, 2, new BigDecimal("50.00"));   // Alice → Bob
        service.transfer(2, 1, new BigDecimal("25.00"));   // Bob → Alice

        assertEquals(new BigDecimal("1500.00"), totalMoney(),
                "Total money must be 1500 after multiple transfers");
    }

    // ── Rollback verification ─────────────────────────────────────

    @Test
    @Order(10)
    void failedTransfer_senderBalanceUnchanged() throws Exception {
        BigDecimal aliceBefore = service.getBalance(1).getBalance();

        assertThrows(BankingException.class, () ->
                service.transfer(1, 2, new BigDecimal("99999.00")));

        assertEquals(aliceBefore, service.getBalance(1).getBalance(),
                "Sender balance must not change when transfer fails");
    }

    @Test
    @Order(11)
    void failedTransfer_receiverBalanceUnchanged() throws Exception {
        BigDecimal bobBefore = service.getBalance(2).getBalance();

        assertThrows(BankingException.class, () ->
                service.transfer(1, 2, new BigDecimal("99999.00")));

        assertEquals(bobBefore, service.getBalance(2).getBalance(),
                "Receiver balance must not change when transfer fails");
    }

    @Test
    @Order(12)
    void transferToNonexistent_shouldRollbackCompletely() throws Exception {
        BigDecimal aliceBefore = service.getBalance(1).getBalance();

        assertThrows(BankingException.class, () ->
                service.transfer(1, 999, new BigDecimal("10.00")));

        assertEquals(aliceBefore, service.getBalance(1).getBalance(),
                "Sender balance must not change when destination doesn't exist");
    }

    // ── History verification ──────────────────────────────────────

    @Test
    @Order(20)
    void history_shouldRecordSuccessfulTransfers() throws Exception {
        List<Transaction> aliceHistory = service.getHistory(1);

        boolean hasTransfer = aliceHistory.stream()
                .anyMatch(t -> t.getType() == Transaction.Type.TRANSFER);
        assertTrue(hasTransfer, "Alice should have transfer in history");
    }

    @Test
    @Order(21)
    void history_shouldNotRecordFailedTransfers() throws Exception {
        int historyBefore = service.getHistory(1).size();

        assertThrows(BankingException.class, () ->
                service.transfer(1, 2, new BigDecimal("99999.00")));

        int historyAfter = service.getHistory(1).size();
        assertEquals(historyBefore, historyAfter,
                "Failed transfers must not appear in history");
    }

    @Test
    @Order(22)
    void history_transferAppearsForBothParties() throws Exception {
        // Find the last transfer in Alice's history
        List<Transaction> aliceHistory = service.getHistory(1);
        Transaction lastTransfer = aliceHistory.stream()
                .filter(t -> t.getType() == Transaction.Type.TRANSFER)
                .findFirst()
                .orElseThrow();

        // The same transaction should appear in Bob's history
        List<Transaction> bobHistory = service.getHistory(2);
        boolean found = bobHistory.stream()
                .anyMatch(t -> t.getId() == lastTransfer.getId());
        assertTrue(found, "Transfer should appear in both sender and receiver history");
    }

    @Test
    @Order(23)
    void history_transactionsHaveTimestamps() throws Exception {
        List<Transaction> history = service.getHistory(1);
        for (Transaction txn : history) {
            assertTrue(txn.getTimestamp() > 0, "Every transaction must have a timestamp");
            assertNotNull(txn.getFormattedTimestamp(), "Formatted timestamp must not be null");
        }
    }

    // ── Edge cases ────────────────────────────────────────────────

    @Test
    @Order(30)
    void transfer_exactBalance_shouldSucceed() throws Exception {
        // Create a temporary account with known balance
        Account temp = service.createAccount("Temp", new BigDecimal("100.00"));

        service.transfer(temp.getId(), 1, new BigDecimal("100.00"));

        assertEquals(new BigDecimal("0.00"),
                service.getBalance(temp.getId()).getBalance(),
                "Should be able to transfer entire balance");
    }

    @Test
    @Order(31)
    void transfer_negativeAmount_shouldFail() {
        assertThrows(BankingException.class, () ->
                service.transfer(1, 2, new BigDecimal("-10.00")));
    }

    @Test
    @Order(32)
    void transfer_toSelf_shouldFail() {
        assertThrows(BankingException.class, () ->
                service.transfer(1, 1, new BigDecimal("10.00")));
    }

    @Test
    @Order(33)
    void smallAmounts_shouldMaintainPrecision() throws Exception {
        Account penny = service.createAccount("Penny", new BigDecimal("0.01"));
        service.deposit(penny.getId(), new BigDecimal("0.01"));
        service.deposit(penny.getId(), new BigDecimal("0.01"));

        assertEquals(new BigDecimal("0.03"),
                service.getBalance(penny.getId()).getBalance(),
                "Three pennies should be exactly 0.03");
    }
}
