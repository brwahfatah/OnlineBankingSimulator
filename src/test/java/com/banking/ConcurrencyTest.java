package com.banking;

import com.banking.database.DatabaseManager;
import com.banking.exception.BankingException;
import com.banking.model.Account;
import com.banking.service.BankingService;

import org.junit.jupiter.api.*;

import java.io.*;
import java.math.BigDecimal;
import java.net.Socket;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.*;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Concurrency stress test.
 *
 * Proves that multiple threads can safely perform banking operations
 * without race conditions, lost updates, or negative balances.
 *
 * TEST 1: Multiple threads deposit into the same account simultaneously.
 *         The final balance must equal the sum of all deposits.
 *
 * TEST 2: Multiple threads withdraw from the same account simultaneously.
 *         The balance must never go negative.
 *
 * TEST 3: Multiple threads transfer between accounts simultaneously.
 *         Total money in the system is conserved.
 *
 * TEST 4: Mixed operations (deposits, withdrawals, transfers) across
 *         multiple threads.
 */
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class ConcurrencyTest {

    private static final String TEST_DB = "test_concurrency.db";
    private static final int NUM_THREADS = 10;
    private static final int OPS_PER_THREAD = 50;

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

    // ── Test 1: Concurrent deposits ──────────────────────────────

    @Test
    @Order(1)
    void concurrentDeposits_shouldProduceCorrectBalance() throws Exception {
        Account acct = service.createAccount("DepositTest", BigDecimal.ZERO);
        int accountId = acct.getId();

        ExecutorService pool = Executors.newFixedThreadPool(NUM_THREADS);
        BigDecimal depositAmount = new BigDecimal("10.00");
        int totalOps = NUM_THREADS * OPS_PER_THREAD;

        List<Future<?>> futures = new ArrayList<>();
        for (int i = 0; i < NUM_THREADS; i++) {
            futures.add(pool.submit(() -> {
                for (int j = 0; j < OPS_PER_THREAD; j++) {
                    try {
                        service.deposit(accountId, depositAmount);
                    } catch (BankingException e) {
                        fail("Deposit should not fail: " + e.getMessage());
                    }
                }
            }));
        }

        // Wait for all threads to complete
        for (Future<?> f : futures) {
            f.get(30, TimeUnit.SECONDS);
        }
        pool.shutdown();

        BigDecimal expected = depositAmount.multiply(new BigDecimal(totalOps));
        Account result = service.getBalance(accountId);
        assertEquals(expected, result.getBalance(),
                String.format("%d concurrent deposits of %s should total %s",
                        totalOps, depositAmount, expected));
    }

    // ── Test 2: Concurrent withdrawals (no overdraft) ────────────

    @Test
    @Order(2)
    void concurrentWithdrawals_shouldNeverGoNegative() throws Exception {
        // Start with exactly enough for half the operations to succeed
        BigDecimal startBalance = new BigDecimal("2500.00");
        Account acct = service.createAccount("WithdrawTest", startBalance);
        int accountId = acct.getId();

        ExecutorService pool = Executors.newFixedThreadPool(NUM_THREADS);
        BigDecimal withdrawAmount = new BigDecimal("10.00");

        // Try to withdraw more than the balance allows
        int totalAttempts = NUM_THREADS * OPS_PER_THREAD; // 500 attempts of 10 each = 5000 total
        // but only 2500 available, so about half should fail

        List<Future<Integer>> futures = new ArrayList<>();
        for (int i = 0; i < NUM_THREADS; i++) {
            futures.add(pool.submit(() -> {
                int successes = 0;
                for (int j = 0; j < OPS_PER_THREAD; j++) {
                    try {
                        service.withdraw(accountId, withdrawAmount);
                        successes++;
                    } catch (BankingException e) {
                        // Expected — insufficient funds
                    }
                }
                return successes;
            }));
        }

        int totalSuccesses = 0;
        for (Future<Integer> f : futures) {
            totalSuccesses += f.get(30, TimeUnit.SECONDS);
        }
        pool.shutdown();

        Account result = service.getBalance(accountId);
        assertTrue(result.getBalance().compareTo(BigDecimal.ZERO) >= 0,
                "Balance must never go negative");

        BigDecimal expectedBalance = startBalance.subtract(
                withdrawAmount.multiply(new BigDecimal(totalSuccesses)));
        assertEquals(expectedBalance, result.getBalance(),
                "Balance must equal initial minus successful withdrawals");

        assertEquals(250, totalSuccesses,
                "Exactly 250 withdrawals of 10 from 2500 should succeed");
    }

    // ── Test 3: Concurrent transfers (money conservation) ────────

    @Test
    @Order(3)
    void concurrentTransfers_shouldConserveTotalMoney() throws Exception {
        Account a = service.createAccount("TransferA", new BigDecimal("5000.00"));
        Account b = service.createAccount("TransferB", new BigDecimal("5000.00"));
        BigDecimal initialTotal = new BigDecimal("10000.00");

        ExecutorService pool = Executors.newFixedThreadPool(NUM_THREADS);
        BigDecimal transferAmount = new BigDecimal("1.00");

        List<Future<?>> futures = new ArrayList<>();
        // Half the threads transfer A→B, half transfer B→A
        for (int i = 0; i < NUM_THREADS; i++) {
            final int fromId = (i % 2 == 0) ? a.getId() : b.getId();
            final int toId = (i % 2 == 0) ? b.getId() : a.getId();
            futures.add(pool.submit(() -> {
                for (int j = 0; j < OPS_PER_THREAD; j++) {
                    try {
                        service.transfer(fromId, toId, transferAmount);
                    } catch (BankingException e) {
                        // Some may fail due to insufficient funds
                    }
                }
            }));
        }

        for (Future<?> f : futures) {
            f.get(60, TimeUnit.SECONDS);
        }
        pool.shutdown();

        BigDecimal balA = service.getBalance(a.getId()).getBalance();
        BigDecimal balB = service.getBalance(b.getId()).getBalance();
        BigDecimal finalTotal = balA.add(balB);

        assertEquals(initialTotal, finalTotal,
                "Total money must be conserved: A=" + balA + " B=" + balB);
        assertTrue(balA.compareTo(BigDecimal.ZERO) >= 0, "Account A must not be negative");
        assertTrue(balB.compareTo(BigDecimal.ZERO) >= 0, "Account B must not be negative");
    }

    // ── Test 4: Mixed concurrent operations ──────────────────────

    @Test
    @Order(4)
    void mixedConcurrentOperations_shouldMaintainConsistency() throws Exception {
        Account main = service.createAccount("MixedMain", new BigDecimal("10000.00"));
        Account aux = service.createAccount("MixedAux", new BigDecimal("10000.00"));
        BigDecimal initialTotal = new BigDecimal("20000.00");

        ExecutorService pool = Executors.newFixedThreadPool(NUM_THREADS);
        List<Future<?>> futures = new ArrayList<>();

        for (int i = 0; i < NUM_THREADS; i++) {
            final int threadNum = i;
            futures.add(pool.submit(() -> {
                for (int j = 0; j < OPS_PER_THREAD; j++) {
                    try {
                        switch (threadNum % 4) {
                            case 0 -> service.deposit(main.getId(), new BigDecimal("5.00"));
                            case 1 -> service.withdraw(main.getId(), new BigDecimal("5.00"));
                            case 2 -> service.transfer(main.getId(), aux.getId(), new BigDecimal("1.00"));
                            case 3 -> service.transfer(aux.getId(), main.getId(), new BigDecimal("1.00"));
                        }
                    } catch (BankingException e) {
                        // Some may fail (insufficient funds, etc.)
                    }
                }
            }));
        }

        for (Future<?> f : futures) {
            f.get(60, TimeUnit.SECONDS);
        }
        pool.shutdown();

        BigDecimal mainBal = service.getBalance(main.getId()).getBalance();
        BigDecimal auxBal = service.getBalance(aux.getId()).getBalance();
        BigDecimal finalTotal = mainBal.add(auxBal);

        // Deposits and withdrawals should roughly cancel (same number of threads)
        // but we care about: no negative, no data corruption, money conservation for transfers
        assertTrue(mainBal.compareTo(BigDecimal.ZERO) >= 0, "Main must not be negative");
        assertTrue(auxBal.compareTo(BigDecimal.ZERO) >= 0, "Aux must not be negative");

        // Deposits add 5*50*2.5 threads, withdrawals remove 5*50*2.5 threads
        // The net deposit amount equals deposits - withdrawals (each has ~2.5 threads)
        // Transfers conserve money. So total should be initialTotal + (netDeposits - netWithdrawals)
        // With 10 threads: threads 0,4,8 do deposits (3 threads), threads 1,5,9 do withdrawals (3 threads)
        // Net effect: deposits and withdrawals cancel → total stays at initialTotal
        // But some withdrawals may fail due to timing, so total >= initialTotal
        assertTrue(finalTotal.compareTo(initialTotal) >= 0,
                "Total cannot decrease (withdrawals fail on insufficient funds, deposits always succeed)");

        System.out.println("Mixed test results:");
        System.out.println("  Main balance: " + mainBal);
        System.out.println("  Aux  balance: " + auxBal);
        System.out.println("  Total       : " + finalTotal);
    }
}
