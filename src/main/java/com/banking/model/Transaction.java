package com.banking.model;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

/**
 * Represents a banking transaction (deposit, withdrawal, or transfer).
 * Instances are immutable snapshots of completed transactions stored in
 * the database.
 */
public class Transaction {

    public enum Type {
        DEPOSIT, WITHDRAWAL, TRANSFER
    }

    private static final DateTimeFormatter FORMATTER =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
                    .withZone(ZoneId.systemDefault());

    private final int id;
    private final int sourceAccountId;
    private final int destinationAccountId;
    private final BigDecimal amount;
    private final Type type;
    private final long timestamp; // epoch seconds

    public Transaction(int id, int sourceAccountId, int destinationAccountId,
                       BigDecimal amount, Type type, long timestamp) {
        this.id = id;
        this.sourceAccountId = sourceAccountId;
        this.destinationAccountId = destinationAccountId;
        this.amount = amount;
        this.type = type;
        this.timestamp = timestamp;
    }

    public int getId() {
        return id;
    }

    public int getSourceAccountId() {
        return sourceAccountId;
    }

    public int getDestinationAccountId() {
        return destinationAccountId;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public Type getType() {
        return type;
    }

    public long getTimestamp() {
        return timestamp;
    }

    public String getFormattedTimestamp() {
        return FORMATTER.format(Instant.ofEpochSecond(timestamp));
    }

    @Override
    public String toString() {
        return switch (type) {
            case DEPOSIT -> String.format("TXN#%d  DEPOSIT   +%s  → Account#%d  [%s]",
                    id, amount.toPlainString(), destinationAccountId, getFormattedTimestamp());
            case WITHDRAWAL -> String.format("TXN#%d  WITHDRAW  -%s  ← Account#%d  [%s]",
                    id, amount.toPlainString(), sourceAccountId, getFormattedTimestamp());
            case TRANSFER -> String.format("TXN#%d  TRANSFER  %s  Account#%d → Account#%d  [%s]",
                    id, amount.toPlainString(), sourceAccountId, destinationAccountId, getFormattedTimestamp());
        };
    }
}
