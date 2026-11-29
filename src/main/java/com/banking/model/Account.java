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

    public Account(int id, String name, BigDecimal balance) {
        this.id = id;
        this.name = name;
        this.balance = balance;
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

    @Override
    public String toString() {
        return String.format("Account{id=%d, name='%s', balance=%s}", id, name, balance.toPlainString());
    }
}
