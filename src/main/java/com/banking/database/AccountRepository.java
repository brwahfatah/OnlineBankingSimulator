package com.banking.database;

import com.banking.model.Account;
import com.banking.util.MoneyUtils;

import java.math.BigDecimal;
import java.sql.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Data-access object for the accounts table.
 *
 * Every public method synchronises on the DatabaseManager so that only
 * one thread writes at a time. This is the safest pattern for SQLite,
 * which serialises writes internally.
 *
 * All monetary values travel as BigDecimal ↔ TEXT (the exact decimal
 * string). We never use getDouble/setDouble for money.
 */
public class AccountRepository {

    private final DatabaseManager db;

    public AccountRepository(DatabaseManager db) {
        this.db = db;
    }

    /** Create a new account with no owner (backward compatible). */
    public Account create(String name, BigDecimal initialBalance) throws SQLException {
        return create(name, initialBalance, 0);
    }

    /** Create a new account owned by the given user. */
    public Account create(String name, BigDecimal initialBalance, int ownerId) throws SQLException {
        BigDecimal bal = MoneyUtils.normalize(initialBalance);
        String sql = "INSERT INTO accounts (name, balance, owner_id) VALUES (?, ?, ?)";
        synchronized (db) {
            try (PreparedStatement ps = db.getConnection().prepareStatement(sql,
                    Statement.RETURN_GENERATED_KEYS)) {
                ps.setString(1, name);
                ps.setString(2, bal.toPlainString());
                ps.setInt(3, ownerId);
                ps.executeUpdate();
                try (ResultSet keys = ps.getGeneratedKeys()) {
                    keys.next();
                    return new Account(keys.getInt(1), name, bal, ownerId);
                }
            }
        }
    }

    /** Find an account by ID, or empty if it doesn't exist. */
    public Optional<Account> findById(int id) throws SQLException {
        String sql = "SELECT id, name, balance, owner_id FROM accounts WHERE id = ?";
        synchronized (db) {
            try (PreparedStatement ps = db.getConnection().prepareStatement(sql)) {
                ps.setInt(1, id);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        return Optional.of(mapRow(rs));
                    }
                    return Optional.empty();
                }
            }
        }
    }

    /** List every account. */
    public List<Account> findAll() throws SQLException {
        String sql = "SELECT id, name, balance, owner_id FROM accounts ORDER BY id";
        List<Account> accounts = new ArrayList<>();
        synchronized (db) {
            try (Statement stmt = db.getConnection().createStatement();
                 ResultSet rs = stmt.executeQuery(sql)) {
                while (rs.next()) {
                    accounts.add(mapRow(rs));
                }
            }
        }
        return accounts;
    }

    /** List accounts owned by a specific user. */
    public List<Account> findByOwner(int ownerId) throws SQLException {
        String sql = "SELECT id, name, balance, owner_id FROM accounts WHERE owner_id = ? ORDER BY id";
        List<Account> accounts = new ArrayList<>();
        synchronized (db) {
            try (PreparedStatement ps = db.getConnection().prepareStatement(sql)) {
                ps.setInt(1, ownerId);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        accounts.add(mapRow(rs));
                    }
                }
            }
        }
        return accounts;
    }

    /**
     * Atomically update the balance of an account.
     *
     * This is called from within a database transaction managed by the
     * service layer — it must NOT open its own transaction.
     */
    public void updateBalance(int accountId, BigDecimal newBalance,
                              Connection txnConn) throws SQLException {
        String sql = "UPDATE accounts SET balance = ? WHERE id = ?";
        try (PreparedStatement ps = txnConn.prepareStatement(sql)) {
            ps.setString(1, MoneyUtils.normalize(newBalance).toPlainString());
            ps.setInt(2, accountId);
            int rows = ps.executeUpdate();
            if (rows == 0) {
                throw new SQLException("Account not found: " + accountId);
            }
        }
    }

    /**
     * Read the current balance inside an existing transaction connection.
     * Used by the service layer for atomic read-then-write sequences.
     */
    public BigDecimal getBalance(int accountId, Connection txnConn) throws SQLException {
        String sql = "SELECT balance FROM accounts WHERE id = ?";
        try (PreparedStatement ps = txnConn.prepareStatement(sql)) {
            ps.setInt(1, accountId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    throw new SQLException("Account not found: " + accountId);
                }
                return new BigDecimal(rs.getString("balance"));
            }
        }
    }

    // ── internal ──────────────────────────────────────────────────

    private Account mapRow(ResultSet rs) throws SQLException {
        return new Account(
                rs.getInt("id"),
                rs.getString("name"),
                new BigDecimal(rs.getString("balance")),
                rs.getInt("owner_id")
        );
    }
}
