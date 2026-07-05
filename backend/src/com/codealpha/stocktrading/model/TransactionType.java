package com.codealpha.stocktrading.model;

/**
 * The direction of a trade. Kept as an enum (rather than a raw String/boolean)
 * so that the compiler enforces valid values everywhere a transaction type is used.
 */
public enum TransactionType {
    BUY,
    SELL
}
