package com.codealpha.stocktrading.model;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * A point-in-time snapshot of a user's total account value (cash + value of
 * all holdings at the market price when the snapshot was taken). A series of
 * these is what powers the "portfolio performance over time" chart.
 */
public class PortfolioSnapshot {

    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final String username;
    private final LocalDateTime timestamp;
    private final double cashBalance;
    private final double holdingsValue;
    private final double totalValue;

    public PortfolioSnapshot(String username, LocalDateTime timestamp, double cashBalance, double holdingsValue) {
        this.username = username;
        this.timestamp = timestamp;
        this.cashBalance = cashBalance;
        this.holdingsValue = holdingsValue;
        this.totalValue = Math.round((cashBalance + holdingsValue) * 100.0) / 100.0;
    }

    public String getUsername() { return username; }
    public LocalDateTime getTimestamp() { return timestamp; }
    public String getTimestampFormatted() { return timestamp.format(FMT); }
    public double getCashBalance() { return cashBalance; }
    public double getHoldingsValue() { return holdingsValue; }
    public double getTotalValue() { return totalValue; }

    public static DateTimeFormatter formatter() { return FMT; }
}
