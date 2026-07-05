package com.codealpha.stocktrading.model;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.ArrayList;

/**
 * Represents a single tradable stock in the simulated market.
 *
 * Encapsulation: the price fields are private and only mutated through
 * {@link #updatePrice(double)}, which is also responsible for keeping the
 * rolling price history used to draw sparkline charts on the frontend and
 * for computing the day's percentage change.
 */
public class Stock {

    private static final int MAX_HISTORY_POINTS = 60;

    private final String symbol;
    private final String companyName;
    private double openPrice;       // price at the start of the simulated session
    private double currentPrice;
    private double previousPrice;   // price one tick ago, used to color the last move
    private final Deque<Double> history = new ArrayDeque<>();

    public Stock(String symbol, String companyName, double openingPrice) {
        this.symbol = symbol;
        this.companyName = companyName;
        this.openPrice = openingPrice;
        this.currentPrice = openingPrice;
        this.previousPrice = openingPrice;
        this.history.add(openingPrice);
    }

    /** Applies a new tick price coming from the market data simulation. */
    public synchronized void updatePrice(double newPrice) {
        this.previousPrice = this.currentPrice;
        this.currentPrice = Math.max(0.01, round2(newPrice));
        this.history.addLast(this.currentPrice);
        if (this.history.size() > MAX_HISTORY_POINTS) {
            this.history.removeFirst();
        }
    }

    public synchronized double getCurrentPrice() {
        return currentPrice;
    }

    public synchronized double getPreviousPrice() {
        return previousPrice;
    }

    public synchronized double getDayChangeAmount() {
        return round2(currentPrice - openPrice);
    }

    public synchronized double getDayChangePercent() {
        if (openPrice == 0) return 0;
        return round2(((currentPrice - openPrice) / openPrice) * 100.0);
    }

    public synchronized List<Double> getHistory() {
        return new ArrayList<>(history);
    }

    public String getSymbol() {
        return symbol;
    }

    public String getCompanyName() {
        return companyName;
    }

    public synchronized double getOpenPrice() {
        return openPrice;
    }

    private static double round2(double v) {
        return Math.round(v * 100.0) / 100.0;
    }

    @Override
    public String toString() {
        return symbol + " (" + companyName + ") @ " + currentPrice;
    }
}
