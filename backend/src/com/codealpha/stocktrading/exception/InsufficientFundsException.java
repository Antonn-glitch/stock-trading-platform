package com.codealpha.stocktrading.exception;

/** Thrown when a buy order costs more than the user's available cash balance. */
public class InsufficientFundsException extends RuntimeException {
    public InsufficientFundsException(String message) {
        super(message);
    }
}
