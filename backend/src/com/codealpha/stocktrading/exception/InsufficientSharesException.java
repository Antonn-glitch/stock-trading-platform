package com.codealpha.stocktrading.exception;

/** Thrown when a sell order asks for more shares than the user currently holds. */
public class InsufficientSharesException extends RuntimeException {
    public InsufficientSharesException(String message) {
        super(message);
    }
}
