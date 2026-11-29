package com.banking.database;

import com.banking.model.Transaction;

import java.math.BigDecimal;
import java.sql.*;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * Data-access object for the transactions table.
 *
 * Transactions are immutable records — once written they are never
 * updated or deleted. This class provides insert and query operations.
 */
public class TransactionRepository {

    private final DatabaseManager db;

    public TransactionRepository(DatabaseManager db) {
        this.db = db;
    }

    /**
     * Record a transaction inside an existing database transaction.
     * Returns the generated transaction ID.
     */
    public int record(int src, int dest, BigDecimal amount,
                      Transaction.Type type, Connection txnConn) throws SQLException {
        String sql = "INSERT INTO transactions (src, dest, amount, type, timestamp) VALUES (?, ?, ?, ?, ?)";
        try (PreparedStatement ps = txnConn.prepareStatement(sql,
                Statement.RETURN_GENERATED_KEYS)) {
            if (src > 0) ps.setInt(1, src); else ps.setNull(1, Types.INTEGER);
            if (dest > 0) ps.setInt(2, dest); else ps.setNull(2, Types.INTEGER);
            ps.setString(3, amount.toPlainString());
            ps.setString(4, type.name());
            ps.setLong(5, Instant.now().getEpochSecond());
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                keys.next();
                return keys.getInt(1);
            }
        }
    }

    /** Retrieve all transactions involving a given account (as source or destination). */
    public List<Transaction> findByAccountId(int accountId) throws SQLException {
        String sql = """
            SELECT id, src, dest, amount, type, timestamp
            FROM transactions
            WHERE src = ? OR dest = ?
            ORDER BY timestamp DESC, id DESC
            """;
        List<Transaction> list = new ArrayList<>();
        synchronized (db) {
            try (PreparedStatement ps = db.getConnection().prepareStatement(sql)) {
                ps.setInt(1, accountId);
                ps.setInt(2, accountId);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        list.add(mapRow(rs));
                    }
                }
            }
        }
        return list;
    }

    // ── internal ──────────────────────────────────────────────────

    private Transaction mapRow(ResultSet rs) throws SQLException {
        return new Transaction(
                rs.getInt("id"),
                rs.getObject("src") != null ? rs.getInt("src") : 0,
                rs.getObject("dest") != null ? rs.getInt("dest") : 0,
                new BigDecimal(rs.getString("amount")),
                Transaction.Type.valueOf(rs.getString("type")),
                rs.getLong("timestamp")
        );
    }
}
