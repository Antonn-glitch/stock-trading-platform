package com.codealpha.stocktrading.model;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * An immutable record of one executed trade. Once created a transaction is
 * never mutated - it is the audit trail of everything that happened to a
 * user's portfolio over time.
 */
public class Transaction {

    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final String id;
    private final String username;
    private final String symbol;
    private final TransactionType type;
    private final int quantity;
    private final double pricePerUnit;
    private final double totalAmount;
    private final LocalDateTime timestamp;

    public Transaction(String id, String username, String symbol, TransactionType type,
                        int quantity, double pricePerUnit, LocalDateTime timestamp) {
        this.id = id;
        this.username = username;
        this.symbol = symbol;
        this.type = type;
        this.quantity = quantity;
        this.pricePerUnit = pricePerUnit;
        this.totalAmount = Math.round(quantity * pricePerUnit * 100.0) / 100.0;
        this.timestamp = timestamp;
    }

    public String getId() { return id; }
    public String getUsername() { return username; }
    public String getSymbol() { return symbol; }
    public TransactionType getType() { return type; }
    public int getQuantity() { return quantity; }
    public double getPricePerUnit() { return pricePerUnit; }
    public double getTotalAmount() { return totalAmount; }
    public LocalDateTime getTimestamp() { return timestamp; }
    public String getTimestampFormatted() { return timestamp.format(FMT); }

    public static DateTimeFormatter formatter() { return FMT; }
}
