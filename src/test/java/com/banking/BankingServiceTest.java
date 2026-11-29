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
 * Day 2 tests — validates every BankingService operation, including
 * edge cases like insufficient funds, missing accounts, and zero/negative
 * amounts.
 */
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class BankingServiceTest {

    private static final String TEST_DB = "test_service.db";
    private static DatabaseManager db;
    private static BankingService service;

    @BeforeAll
    static void setUp() throws Exception {
        new File(TEST_DB).delete();
        db = new DatabaseManager(TEST_DB);
        db.initialise();
        service = new BankingService(db);
    }

    @AfterAll
    static void tearDown() {
        db.shutdown();
        new File(TEST_DB).delete();
        new File(TEST_DB + "-wal").delete();
        new File(TEST_DB + "-shm").delete();
    }

    // ── Account creation ──────────────────────────────────────────

    @Test
    @Order(1)
    void createAccount_withValidBalance() throws Exception {
        Account acct = service.createAccount("John", new BigDecimal("500.00"));
        assertEquals(1, acct.getId());
        assertEquals("John", acct.getName());
        assertEquals(new BigDecimal("500.00"), acct.getBalance());
    }

    @Test
    @Order(2)
    void createAccount_withZeroBalance() throws Exception {
        Account acct = service.createAccount("Jane", BigDecimal.ZERO);
        assertEquals(2, acct.getId());
        assertEquals(new BigDecimal("0.00"), acct.getBalance());
    }

    @Test
    @Order(3)
    void createAccount_negativeBalance_shouldFail() {
        BankingException ex = assertThrows(BankingException.class, () ->
                service.createAccount("Bad", new BigDecimal("-100")));
        assertTrue(ex.getMessage().contains("not be negative"));
    }

    @Test
    @Order(4)
    void createAccount_emptyName_shouldFail() {
        assertThrows(BankingException.class, () ->
                service.createAccount("", new BigDecimal("100")));
    }

    @Test
    @Order(5)
    void createAccount_blankName_shouldFail() {
        assertThrows(BankingException.class, () ->
                service.createAccount("   ", new BigDecimal("100")));
    }

    // ── Deposit ───────────────────────────────────────────────────

    @Test
    @Order(10)
    void deposit_validAmount() throws Exception {
        int txnId = service.deposit(1, new BigDecimal("200.00"));
        assertTrue(txnId > 0, "Should return a positive transaction ID");

        Account acct = service.getBalance(1);
        assertEquals(new BigDecimal("700.00"), acct.getBalance());
    }

    @Test
    @Order(11)
    void deposit_zeroAmount_shouldFail() {
        assertThrows(BankingException.class, () ->
                service.deposit(1, BigDecimal.ZERO));
    }

    @Test
    @Order(12)
    void deposit_negativeAmount_shouldFail() {
        assertThrows(BankingException.class, () ->
                service.deposit(1, new BigDecimal("-50")));
    }

    @Test
    @Order(13)
    void deposit_nonexistentAccount_shouldFail() {
        assertThrows(BankingException.class, () ->
                service.deposit(999, new BigDecimal("100")));
    }

    // ── Withdrawal ────────────────────────────────────────────────

    @Test
    @Order(20)
    void withdraw_validAmount() throws Exception {
        int txnId = service.withdraw(1, new BigDecimal("100.00"));
        assertTrue(txnId > 0);

        Account acct = service.getBalance(1);
        assertEquals(new BigDecimal("600.00"), acct.getBalance());
    }

    @Test
    @Order(21)
    void withdraw_insufficientFunds_shouldFail() {
        BankingException ex = assertThrows(BankingException.class, () ->
                service.withdraw(1, new BigDecimal("9999.00")));
        assertTrue(ex.getMessage().contains("Insufficient funds"));
    }

    @Test
    @Order(22)
    void withdraw_zeroAmount_shouldFail() {
        assertThrows(BankingException.class, () ->
                service.withdraw(1, BigDecimal.ZERO));
    }

    @Test
    @Order(23)
    void withdraw_exactBalance_shouldSucceed() throws Exception {
        // Jane has 0.00, so deposit first
        service.deposit(2, new BigDecimal("50.00"));
        service.withdraw(2, new BigDecimal("50.00"));

        Account jane = service.getBalance(2);
        assertEquals(new BigDecimal("0.00"), jane.getBalance());
    }

    @Test
    @Order(24)
    void withdraw_nonexistentAccount_shouldFail() {
        assertThrows(BankingException.class, () ->
                service.withdraw(999, new BigDecimal("10")));
    }

    // ── Balance ───────────────────────────────────────────────────

    @Test
    @Order(30)
    void getBalance_existingAccount() throws Exception {
        Account acct = service.getBalance(1);
        assertNotNull(acct);
        assertEquals("John", acct.getName());
    }

    @Test
    @Order(31)
    void getBalance_nonexistentAccount_shouldFail() {
        assertThrows(BankingException.class, () ->
                service.getBalance(999));
    }

    // ── Transfer ──────────────────────────────────────────────────

    @Test
    @Order(40)
    void transfer_validAmount() throws Exception {
        // John has 600.00, transfer 50 to Jane
        int txnId = service.transfer(1, 2, new BigDecimal("50.00"));
        assertTrue(txnId > 0);

        Account john = service.getBalance(1);
        Account jane = service.getBalance(2);
        assertEquals(new BigDecimal("550.00"), john.getBalance());
        assertEquals(new BigDecimal("50.00"), jane.getBalance());
    }

    @Test
    @Order(41)
    void transfer_insufficientFunds_shouldFail() {
        BankingException ex = assertThrows(BankingException.class, () ->
                service.transfer(1, 2, new BigDecimal("9999.00")));
        assertTrue(ex.getMessage().contains("Insufficient funds"));
    }

    @Test
    @Order(42)
    void transfer_toSameAccount_shouldFail() {
        BankingException ex = assertThrows(BankingException.class, () ->
                service.transfer(1, 1, new BigDecimal("10")));
        assertTrue(ex.getMessage().contains("same account"));
    }

    @Test
    @Order(43)
    void transfer_toNonexistentAccount_shouldFail() {
        assertThrows(BankingException.class, () ->
                service.transfer(1, 999, new BigDecimal("10")));
    }

    @Test
    @Order(44)
    void transfer_fromNonexistentAccount_shouldFail() {
        assertThrows(BankingException.class, () ->
                service.transfer(999, 1, new BigDecimal("10")));
    }

    @Test
    @Order(45)
    void transfer_zeroAmount_shouldFail() {
        assertThrows(BankingException.class, () ->
                service.transfer(1, 2, BigDecimal.ZERO));
    }

    @Test
    @Order(46)
    void transfer_rollbackOnFailure_shouldPreserveBalances() throws Exception {
        Account johnBefore = service.getBalance(1);
        Account janeBefore = service.getBalance(2);

        // Attempt transfer that exceeds balance
        assertThrows(BankingException.class, () ->
                service.transfer(1, 2, new BigDecimal("99999")));

        // Balances must be unchanged
        Account johnAfter = service.getBalance(1);
        Account janeAfter = service.getBalance(2);
        assertEquals(johnBefore.getBalance(), johnAfter.getBalance(),
                "Sender balance must not change on failed transfer");
        assertEquals(janeBefore.getBalance(), janeAfter.getBalance(),
                "Receiver balance must not change on failed transfer");
    }

    // ── History ───────────────────────────────────────────────────

    @Test
    @Order(50)
    void getHistory_shouldReturnAllTransactions() throws Exception {
        List<Transaction> history = service.getHistory(1);
        assertFalse(history.isEmpty(), "John should have transaction history");
        // John: initial deposit (500), deposit (200), withdrawal (100), transfer out (50)
        assertTrue(history.size() >= 4, "John should have at least 4 transactions");
    }

    @Test
    @Order(51)
    void getHistory_nonexistentAccount_shouldFail() {
        assertThrows(BankingException.class, () ->
                service.getHistory(999));
    }

    // ── Precision test ────────────────────────────────────────────

    @Test
    @Order(60)
    void moneyPrecision_shouldNotDrift() throws Exception {
        Account acct = service.createAccount("Precision", new BigDecimal("0.10"));
        service.deposit(acct.getId(), new BigDecimal("0.20"));

        Account result = service.getBalance(acct.getId());
        assertEquals(new BigDecimal("0.30"), result.getBalance(),
                "0.10 + 0.20 must be exactly 0.30");
    }
}
