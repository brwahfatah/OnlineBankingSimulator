package com.banking.model;

import java.math.BigDecimal;

/**
 * Represents a bank account. This is a simple data carrier — it holds
 * the account ID, owner name, and current balance. The database is the
 * source of truth; instances of this class are snapshots.
 */
public class Account {

    private final int id;
    private final String name;
    private final BigDecimal balance;
    private final int ownerId;

    public Account(int id, String name, BigDecimal balance) {
        this(id, name, balance, 0);
    }

    public Account(int id, String name, BigDecimal balance, int ownerId) {
        this.id = id;
        this.name = name;
        this.balance = balance;
        this.ownerId = ownerId;
    }

    public int getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public BigDecimal getBalance() {
        return balance;
    }

    public int getOwnerId() {
        return ownerId;
    }

    @Override
    public String toString() {
        return String.format("Account{id=%d, name='%s', balance=%s, ownerId=%d}",
                id, name, balance.toPlainString(), ownerId);
    }
}
