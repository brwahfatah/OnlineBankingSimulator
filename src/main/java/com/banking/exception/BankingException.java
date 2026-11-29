package com.banking.exception;

/**
 * Thrown when a banking operation fails for a business-logic reason:
 * insufficient funds, account not found, invalid amount, etc.
 * This separates expected user errors from unexpected system failures.
 */
public class BankingException extends Exception {

    public BankingException(String message) {
        super(message);
    }

    public BankingException(String message, Throwable cause) {
        super(message, cause);
    }
}
