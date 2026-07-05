package com.codealpha.stocktrading.model;

/**
 * A single position a user holds in one stock: how many shares, and the
 * weighted-average price paid for them. Used to compute unrealized
 * profit/loss against the live market price.
 */
public class Holding {

    private final String symbol;
    private int quantity;
    private double avgBuyPrice;

    public Holding(String symbol, int quantity, double avgBuyPrice) {
        this.symbol = symbol;
        this.quantity = quantity;
        this.avgBuyPrice = avgBuyPrice;
    }

    /** Folds an additional buy into this holding, recomputing the weighted average cost. */
    public synchronized void addShares(int additionalQty, double price) {
        double totalCostSoFar = avgBuyPrice * quantity;
        double newCost = price * additionalQty;
        this.quantity += additionalQty;
        this.avgBuyPrice = round2((totalCostSoFar + newCost) / this.quantity);
    }

    /** Removes shares on a sell. Caller is responsible for checking quantity beforehand. */
    public synchronized void removeShares(int qtyToRemove) {
        if (qtyToRemove > this.quantity) {
            throw new IllegalStateException("Cannot remove more shares than are held");
        }
        this.quantity -= qtyToRemove;
        // avgBuyPrice intentionally left unchanged for the remaining shares
    }

    public synchronized boolean isEmpty() {
        return quantity <= 0;
    }

    public String getSymbol() {
        return symbol;
    }

    public synchronized int getQuantity() {
        return quantity;
    }

    public synchronized double getAvgBuyPrice() {
        return avgBuyPrice;
    }

    public synchronized double getMarketValue(double currentPrice) {
        return round2(quantity * currentPrice);
    }

    public synchronized double getUnrealizedPnl(double currentPrice) {
        return round2((currentPrice - avgBuyPrice) * quantity);
    }

    private static double round2(double v) {
        return Math.round(v * 100.0) / 100.0;
    }
}
