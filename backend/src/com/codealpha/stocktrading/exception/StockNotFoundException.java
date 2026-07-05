package com.codealpha.stocktrading.exception;

/** Thrown when a trade or lookup references a ticker symbol that doesn't exist in the market. */
public class StockNotFoundException extends RuntimeException {
    public StockNotFoundException(String message) {
        super(message);
    }
}
