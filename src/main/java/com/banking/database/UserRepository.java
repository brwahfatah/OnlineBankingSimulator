package com.banking.database;

import com.banking.model.User;

import java.sql.*;
import java.time.Instant;
import java.util.Optional;

public class UserRepository {

    private final DatabaseManager db;

    public UserRepository(DatabaseManager db) {
        this.db = db;
    }

    public User create(String username, String passwordHash) throws SQLException {
        String sql = "INSERT INTO users (username, password_hash, created_at) VALUES (?, ?, ?)";
        long now = Instant.now().getEpochSecond();
        synchronized (db) {
            try (PreparedStatement ps = db.getConnection().prepareStatement(sql,
                    Statement.RETURN_GENERATED_KEYS)) {
                ps.setString(1, username);
                ps.setString(2, passwordHash);
                ps.setLong(3, now);
                ps.executeUpdate();
                try (ResultSet keys = ps.getGeneratedKeys()) {
                    keys.next();
                    return new User(keys.getInt(1), username, now);
                }
            }
        }
    }

    public Optional<User> findByUsername(String username) throws SQLException {
        String sql = "SELECT id, username, created_at FROM users WHERE username = ?";
        synchronized (db) {
            try (PreparedStatement ps = db.getConnection().prepareStatement(sql)) {
                ps.setString(1, username);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        return Optional.of(new User(
                                rs.getInt("id"),
                                rs.getString("username"),
                                rs.getLong("created_at")));
                    }
                    return Optional.empty();
                }
            }
        }
    }

    public Optional<User> findById(int id) throws SQLException {
        String sql = "SELECT id, username, created_at FROM users WHERE id = ?";
        synchronized (db) {
            try (PreparedStatement ps = db.getConnection().prepareStatement(sql)) {
                ps.setInt(1, id);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        return Optional.of(new User(
                                rs.getInt("id"),
                                rs.getString("username"),
                                rs.getLong("created_at")));
                    }
                    return Optional.empty();
                }
            }
        }
    }

    public String getPasswordHash(String username) throws SQLException {
        String sql = "SELECT password_hash FROM users WHERE username = ?";
        synchronized (db) {
            try (PreparedStatement ps = db.getConnection().prepareStatement(sql)) {
                ps.setString(1, username);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        return rs.getString("password_hash");
                    }
                    return null;
                }
            }
        }
    }
}
