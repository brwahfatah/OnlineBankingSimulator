package com.banking.service;

import com.banking.database.DatabaseManager;
import com.banking.database.UserRepository;
import com.banking.exception.BankingException;
import com.banking.model.User;
import com.banking.util.PasswordUtils;

import java.sql.SQLException;
import java.util.Optional;
import java.util.logging.Logger;

public class AuthService {

    private static final Logger LOG = Logger.getLogger(AuthService.class.getName());
    private static final int MIN_USERNAME_LENGTH = 3;
    private static final int MAX_USERNAME_LENGTH = 30;
    private static final int MIN_PASSWORD_LENGTH = 6;

    private final DatabaseManager db;
    private final UserRepository userRepo;

    public AuthService(DatabaseManager db) {
        this.db = db;
        this.userRepo = new UserRepository(db);
    }

    public User register(String username, String password) throws BankingException {
        validateUsername(username);
        validatePassword(password);

        try {
            synchronized (db) {
                Optional<User> existing = userRepo.findByUsername(username);
                if (existing.isPresent()) {
                    throw new BankingException("Username already taken: " + username);
                }
                String hash = PasswordUtils.hash(password);
                User user = userRepo.create(username, hash);
                LOG.info("User registered: " + user.getUsername());
                return user;
            }
        } catch (BankingException e) {
            throw e;
        } catch (SQLException e) {
            throw new BankingException("Registration failed: " + e.getMessage(), e);
        }
    }

    public User login(String username, String password) throws BankingException {
        if (username == null || username.isBlank()) {
            throw new BankingException("Username must not be empty");
        }
        if (password == null || password.isEmpty()) {
            throw new BankingException("Password must not be empty");
        }

        try {
            synchronized (db) {
                String storedHash = userRepo.getPasswordHash(username);
                if (storedHash == null) {
                    throw new BankingException("Invalid username or password");
                }
                if (!PasswordUtils.verify(password, storedHash)) {
                    throw new BankingException("Invalid username or password");
                }
                User user = userRepo.findByUsername(username)
                        .orElseThrow(() -> new BankingException("Invalid username or password"));
                LOG.info("User logged in: " + user.getUsername());
                return user;
            }
        } catch (BankingException e) {
            throw e;
        } catch (SQLException e) {
            throw new BankingException("Login failed: " + e.getMessage(), e);
        }
    }

    private void validateUsername(String username) throws BankingException {
        if (username == null || username.isBlank()) {
            throw new BankingException("Username must not be empty");
        }
        if (username.length() < MIN_USERNAME_LENGTH) {
            throw new BankingException("Username must be at least " + MIN_USERNAME_LENGTH + " characters");
        }
        if (username.length() > MAX_USERNAME_LENGTH) {
            throw new BankingException("Username must be at most " + MAX_USERNAME_LENGTH + " characters");
        }
        if (!username.matches("[a-zA-Z0-9_]+")) {
            throw new BankingException("Username may only contain letters, digits, and underscores");
        }
    }

    private void validatePassword(String password) throws BankingException {
        if (password == null || password.isEmpty()) {
            throw new BankingException("Password must not be empty");
        }
        if (password.length() < MIN_PASSWORD_LENGTH) {
            throw new BankingException("Password must be at least " + MIN_PASSWORD_LENGTH + " characters");
        }
    }
}
