package com.banking.service;

import com.banking.database.AccountRepository;
import com.banking.database.DatabaseManager;
import com.banking.database.TransactionRepository;
import com.banking.exception.BankingException;
import com.banking.model.Account;
import com.banking.model.Transaction;
import com.banking.util.MoneyUtils;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Core banking business logic.
 *
 * Every public method validates its inputs, performs the operation
 * inside a database transaction when necessary, and throws
 * BankingException for user-facing errors. SQLException is wrapped
 * in BankingException so the caller never sees raw JDBC details.
 *
 * CONCURRENCY STRATEGY
 * --------------------
 * We synchronise every write operation on the DatabaseManager instance.
 * SQLite only supports one writer at a time, and WAL mode allows
 * concurrent readers. By holding a single lock for all writes, we:
 *   1. Prevent "database is locked" errors.
 *   2. Guarantee that read-then-write sequences (like checking balance
 *      before withdrawal) are atomic.
 *   3. Keep the code simple enough to explain to a lecturer.
 *
 * The lock object is the DatabaseManager itself — the same object
 * that the repositories synchronise on — so all database writes are
 * serialised through one monitor.
 */
public class BankingService {

    private static final Logger LOG = Logger.getLogger(BankingService.class.getName());

    private final DatabaseManager db;
    private final AccountRepository accountRepo;
    private final TransactionRepository transactionRepo;

    public BankingService(DatabaseManager db) {
        this.db = db;
        this.accountRepo = new AccountRepository(db);
        this.transactionRepo = new TransactionRepository(db);
    }

    public AccountRepository getAccountRepo() {
        return accountRepo;
    }

    // ── Account creation ──────────────────────────────────────────

    public Account createAccount(String name, BigDecimal initialBalance)
            throws BankingException {
        return createAccount(name, initialBalance, 0);
    }

    public Account createAccount(String name, BigDecimal initialBalance, int ownerId)
            throws BankingException {
        validateName(name);
        validateNonNegative(initialBalance, "Initial balance");

        BigDecimal bal = MoneyUtils.normalize(initialBalance);
        try {
            synchronized (db) {
                Connection conn = db.getConnection();
                conn.setAutoCommit(false);
                try {
                    Account account = accountRepo.create(name, bal, ownerId);
                    if (bal.compareTo(BigDecimal.ZERO) > 0) {
                        transactionRepo.record(0, account.getId(), bal,
                                Transaction.Type.DEPOSIT, conn);
                    }
                    conn.commit();
                    LOG.info("Account created: " + account);
                    return account;
                } catch (Exception e) {
                    conn.rollback();
                    throw e;
                } finally {
                    conn.setAutoCommit(true);
                }
            }
        } catch (SQLException e) {
            throw new BankingException("Failed to create account: " + e.getMessage(), e);
        }
    }

    // ── Deposit ───────────────────────────────────────────────────

    /**
     * DEPOSIT <account_id> <amount>
     *
     * Adds money to an account. Amount must be positive.
     * Returns the transaction ID.
     */
    public int deposit(int accountId, BigDecimal amount) throws BankingException {
        validatePositive(amount, "Deposit amount");
        BigDecimal amt = MoneyUtils.normalize(amount);

        try {
            synchronized (db) {
                Connection conn = db.getConnection();
                conn.setAutoCommit(false);
                try {
                    BigDecimal currentBalance = accountRepo.getBalance(accountId, conn);
                    BigDecimal newBalance = currentBalance.add(amt);
                    accountRepo.updateBalance(accountId, newBalance, conn);
                    int txnId = transactionRepo.record(
                            0, accountId, amt, Transaction.Type.DEPOSIT, conn);
                    conn.commit();
                    LOG.info(String.format("Deposit: +%s to Account#%d (new balance: %s) TXN#%d",
                            MoneyUtils.format(amt), accountId,
                            MoneyUtils.format(newBalance), txnId));
                    return txnId;
                } catch (SQLException e) {
                    conn.rollback();
                    if (e.getMessage().contains("Account not found")) {
                        throw new BankingException("Account not found: " + accountId);
                    }
                    throw e;
                } finally {
                    conn.setAutoCommit(true);
                }
            }
        } catch (BankingException e) {
            throw e;
        } catch (SQLException e) {
            throw new BankingException("Deposit failed: " + e.getMessage(), e);
        }
    }

    // ── Withdrawal ────────────────────────────────────────────────

    /**
     * WITHDRAW <account_id> <amount>
     *
     * Removes money from an account. The amount must be positive and
     * must not exceed the current balance.
     * Returns the transaction ID.
     */
    public int withdraw(int accountId, BigDecimal amount) throws BankingException {
        validatePositive(amount, "Withdrawal amount");
        BigDecimal amt = MoneyUtils.normalize(amount);

        try {
            synchronized (db) {
                Connection conn = db.getConnection();
                conn.setAutoCommit(false);
                try {
                    BigDecimal currentBalance = accountRepo.getBalance(accountId, conn);
                    if (currentBalance.compareTo(amt) < 0) {
                        conn.rollback();
                        throw new BankingException(String.format(
                                "Insufficient funds: balance is %s, tried to withdraw %s",
                                MoneyUtils.format(currentBalance), MoneyUtils.format(amt)));
                    }
                    BigDecimal newBalance = currentBalance.subtract(amt);
                    accountRepo.updateBalance(accountId, newBalance, conn);
                    int txnId = transactionRepo.record(
                            accountId, 0, amt, Transaction.Type.WITHDRAWAL, conn);
                    conn.commit();
                    LOG.info(String.format("Withdrawal: -%s from Account#%d (new balance: %s) TXN#%d",
                            MoneyUtils.format(amt), accountId,
                            MoneyUtils.format(newBalance), txnId));
                    return txnId;
                } catch (BankingException e) {
                    throw e;
                } catch (SQLException e) {
                    conn.rollback();
                    if (e.getMessage().contains("Account not found")) {
                        throw new BankingException("Account not found: " + accountId);
                    }
                    throw e;
                } finally {
                    conn.setAutoCommit(true);
                }
            }
        } catch (BankingException e) {
            throw e;
        } catch (SQLException e) {
            throw new BankingException("Withdrawal failed: " + e.getMessage(), e);
        }
    }

    // ── Transfer ──────────────────────────────────────────────────

    /**
     * TRANSFER <from_id> <to_id> <amount>
     *
     * Atomically moves money between two accounts. Both accounts must
     * exist, the sender must have sufficient funds, and the two
     * account IDs must differ.
     * Returns the transaction ID.
     */
    public int transfer(int fromId, int toId, BigDecimal amount)
            throws BankingException {
        validatePositive(amount, "Transfer amount");
        if (fromId == toId) {
            throw new BankingException("Cannot transfer to the same account");
        }
        BigDecimal amt = MoneyUtils.normalize(amount);

        try {
            synchronized (db) {
                Connection conn = db.getConnection();
                conn.setAutoCommit(false);
                try {
                    BigDecimal srcBalance = accountRepo.getBalance(fromId, conn);
                    if (srcBalance.compareTo(amt) < 0) {
                        conn.rollback();
                        throw new BankingException(String.format(
                                "Insufficient funds: balance is %s, tried to transfer %s",
                                MoneyUtils.format(srcBalance), MoneyUtils.format(amt)));
                    }
                    // Verify destination exists
                    accountRepo.getBalance(toId, conn);

                    accountRepo.updateBalance(fromId, srcBalance.subtract(amt), conn);
                    BigDecimal destBalance = accountRepo.getBalance(toId, conn);
                    accountRepo.updateBalance(toId, destBalance.add(amt), conn);

                    int txnId = transactionRepo.record(
                            fromId, toId, amt, Transaction.Type.TRANSFER, conn);
                    conn.commit();
                    LOG.info(String.format(
                            "Transfer: %s from Account#%d → Account#%d TXN#%d",
                            MoneyUtils.format(amt), fromId, toId, txnId));
                    return txnId;
                } catch (BankingException e) {
                    throw e;
                } catch (SQLException e) {
                    conn.rollback();
                    if (e.getMessage().contains("Account not found")) {
                        throw new BankingException("Account not found: " + e.getMessage());
                    }
                    throw e;
                } finally {
                    conn.setAutoCommit(true);
                }
            }
        } catch (BankingException e) {
            throw e;
        } catch (SQLException e) {
            throw new BankingException("Transfer failed: " + e.getMessage(), e);
        }
    }

    // ── Queries ───────────────────────────────────────────────────

    /** BALANCE <account_id> — returns the current account snapshot. */
    public Account getBalance(int accountId) throws BankingException {
        try {
            return accountRepo.findById(accountId)
                    .orElseThrow(() -> new BankingException(
                            "Account not found: " + accountId));
        } catch (SQLException e) {
            throw new BankingException("Failed to retrieve balance: " + e.getMessage(), e);
        }
    }

    /** HISTORY <account_id> — returns all transactions for the account. */
    public List<Transaction> getHistory(int accountId) throws BankingException {
        try {
            if (accountRepo.findById(accountId).isEmpty()) {
                throw new BankingException("Account not found: " + accountId);
            }
            return transactionRepo.findByAccountId(accountId);
        } catch (BankingException e) {
            throw e;
        } catch (SQLException e) {
            throw new BankingException(
                    "Failed to retrieve history: " + e.getMessage(), e);
        }
    }

    // ── Validation helpers ────────────────────────────────────────

    private void validateName(String name) throws BankingException {
        if (name == null || name.isBlank()) {
            throw new BankingException("Account name must not be empty");
        }
        if (name.length() > 100) {
            throw new BankingException("Account name must be 100 characters or fewer");
        }
    }

    private void validatePositive(BigDecimal amount, String label)
            throws BankingException {
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BankingException(label + " must be greater than zero");
        }
    }

    private void validateNonNegative(BigDecimal amount, String label)
            throws BankingException {
        if (amount == null || amount.compareTo(BigDecimal.ZERO) < 0) {
            throw new BankingException(label + " must not be negative");
        }
    }

    // ── Ownership enforcement ────────────────────────────────────

    public void verifyOwnership(int accountId, int userId) throws BankingException {
        try {
            Account acct = accountRepo.findById(accountId)
                    .orElseThrow(() -> new BankingException("Account not found: " + accountId));
            if (acct.getOwnerId() != userId) {
                throw new BankingException("Access denied: you do not own account " + accountId);
            }
        } catch (BankingException e) {
            throw e;
        } catch (Exception e) {
            throw new BankingException("Ownership check failed: " + e.getMessage(), e);
        }
    }

    public List<Account> getAccountsByOwner(int userId) throws BankingException {
        try {
            return accountRepo.findByOwner(userId);
        } catch (Exception e) {
            throw new BankingException("Failed to list accounts: " + e.getMessage(), e);
        }
    }
}
