package com.codealpha.stocktrading.service;

import com.codealpha.stocktrading.dao.DataStore;
import com.codealpha.stocktrading.model.Holding;
import com.codealpha.stocktrading.model.PortfolioSnapshot;
import com.codealpha.stocktrading.model.Stock;
import com.codealpha.stocktrading.model.User;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Computes live portfolio valuation (cash + market value of every holding,
 * unrealized P&L) and is responsible for the "track performance over time"
 * requirement: it periodically records a {@link PortfolioSnapshot} for every
 * user, and exposes that history so the frontend can plot a line chart of
 * total account value over time.
 */
public class PortfolioService {

    private static final int SNAPSHOT_INTERVAL_SECONDS = 30;

    private final DataStore dataStore;
    private final MarketDataService marketDataService;
    private final UserService userService;
    private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "portfolio-snapshot-ticker");
        t.setDaemon(true);
        return t;
    });

    public PortfolioService(DataStore dataStore, MarketDataService marketDataService, UserService userService) {
        this.dataStore = dataStore;
        this.marketDataService = marketDataService;
        this.userService = userService;
    }

    /** Starts the background job that snapshots every user's portfolio value on a timer. */
    public void start() {
        scheduler.scheduleAtFixedRate(this::snapshotAllUsers, SNAPSHOT_INTERVAL_SECONDS,
                SNAPSHOT_INTERVAL_SECONDS, TimeUnit.SECONDS);
    }

    public void stop() {
        scheduler.shutdownNow();
    }

    private void snapshotAllUsers() {
        for (String username : userService.getAllUsernames()) {
            try {
                recordSnapshot(username);
            } catch (Exception ignored) {
                // one user's snapshot failing should never take down the scheduler
            }
        }
    }

    /** Computes the current total portfolio value (cash + market value of holdings). */
    public double getHoldingsValue(String username) {
        Map<String, Holding> holdings = dataStore.getHoldings(username);
        double total = 0;
        for (Holding h : holdings.values()) {
            Stock stock = marketDataService.getStock(h.getSymbol());
            total += h.getMarketValue(stock.getCurrentPrice());
        }
        return Math.round(total * 100.0) / 100.0;
    }

    /** Records a point-in-time snapshot of a user's net worth, for the performance chart. */
    public void recordSnapshot(String username) {
        User user = userService.getUser(username);
        double holdingsValue = getHoldingsValue(username);
        PortfolioSnapshot snapshot = new PortfolioSnapshot(username, LocalDateTime.now(),
                user.getCashBalance(), holdingsValue);
        dataStore.addSnapshot(snapshot);
    }

    public List<PortfolioSnapshot> getPerformanceHistory(String username) {
        return dataStore.getSnapshots(username);
    }

    /**
     * Builds the full portfolio summary shown on the dashboard: cash, each
     * holding's live value and P&L, and account-level totals.
     */
    public Map<String, Object> getPortfolioSummary(String username) {
        User user = userService.getUser(username);
        Map<String, Holding> holdings = dataStore.getHoldings(username);

        List<Map<String, Object>> holdingRows = new ArrayList<>();
        double totalHoldingsValue = 0;
        double totalInvested = 0;
        double totalUnrealizedPnl = 0;

        for (Holding h : holdings.values()) {
            if (h.isEmpty()) continue;
            Stock stock = marketDataService.getStock(h.getSymbol());
            double currentPrice = stock.getCurrentPrice();
            double marketValue = h.getMarketValue(currentPrice);
            double invested = Math.round(h.getQuantity() * h.getAvgBuyPrice() * 100.0) / 100.0;
            double pnl = h.getUnrealizedPnl(currentPrice);
            double pnlPercent = invested == 0 ? 0 : Math.round((pnl / invested) * 10000.0) / 100.0;

            Map<String, Object> row = new LinkedHashMap<>();
            row.put("symbol", h.getSymbol());
            row.put("companyName", stock.getCompanyName());
            row.put("quantity", h.getQuantity());
            row.put("avgBuyPrice", h.getAvgBuyPrice());
            row.put("currentPrice", currentPrice);
            row.put("marketValue", marketValue);
            row.put("investedAmount", invested);
            row.put("unrealizedPnl", pnl);
            row.put("unrealizedPnlPercent", pnlPercent);
            holdingRows.add(row);

            totalHoldingsValue += marketValue;
            totalInvested += invested;
            totalUnrealizedPnl += pnl;
        }

        double totalAccountValue = Math.round((user.getCashBalance() + totalHoldingsValue) * 100.0) / 100.0;
        double overallPnlPercent = totalInvested == 0 ? 0 :
                Math.round((totalUnrealizedPnl / totalInvested) * 10000.0) / 100.0;

        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("username", username);
        summary.put("cashBalance", user.getCashBalance());
        summary.put("holdings", holdingRows);
        summary.put("totalHoldingsValue", Math.round(totalHoldingsValue * 100.0) / 100.0);
        summary.put("totalInvested", Math.round(totalInvested * 100.0) / 100.0);
        summary.put("totalUnrealizedPnl", Math.round(totalUnrealizedPnl * 100.0) / 100.0);
        summary.put("totalAccountValue", totalAccountValue);
        summary.put("overallPnlPercent", overallPnlPercent);
        return summary;
    }
}
