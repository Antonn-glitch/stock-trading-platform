package com.codealpha.stocktrading.dao;

import com.codealpha.stocktrading.model.Holding;
import com.codealpha.stocktrading.model.PortfolioSnapshot;
import com.codealpha.stocktrading.model.Stock;
import com.codealpha.stocktrading.model.Transaction;
import com.codealpha.stocktrading.model.User;

import java.util.List;
import java.util.Map;

/**
 * Abstraction over persistence so the service layer never needs to know
 * whether data lives in flat files or a PostgreSQL database.
 *
 * Two implementations are provided:
 *  - {@link FileDataStore}    : default, zero-setup, persists to plain text files.
 *  - {@link PostgresDataStore}: optional, persists to a PostgreSQL database
 *                                (see backend/db/schema.sql and backend/README.md).
 *
 * Main.java picks which implementation to construct based on
 * backend/config.properties (storage.mode = file | postgres). Everything
 * above this interface (services, HTTP handlers) is completely unaware of
 * the choice - this is the Dependency Inversion / Strategy pattern at work.
 */
public interface DataStore {

    // ---- Users -----------------------------------------------------------
    void saveUser(User user);
    User findUserByUsername(String username);
    boolean userExists(String username);
    /** Persists the user's current cash balance (called after every trade). */
    void updateUserCash(String username, double newCashBalance);
    /** All registered usernames - used to drive periodic portfolio snapshotting. */
    List<String> getAllUsernames();

    // ---- Stocks (market data) ---------------------------------------------
    List<Stock> getAllStocks();
    Stock getStock(String symbol);
    /** Bulk insert used once at startup to seed the simulated market. */
    void saveNewStocks(List<Stock> stocks);
    /** Periodically called to durably persist the latest simulated prices. */
    void persistStockPrices(List<Stock> stocks);

    // ---- Holdings ----------------------------------------------------------
    Map<String, Holding> getHoldings(String username);
    void upsertHolding(String username, Holding holding);
    void deleteHolding(String username, String symbol);

    // ---- Transactions -------------------------------------------------------
    void addTransaction(Transaction transaction);
    List<Transaction> getTransactions(String username);

    // ---- Portfolio performance history --------------------------------------
    void addSnapshot(PortfolioSnapshot snapshot);
    List<PortfolioSnapshot> getSnapshots(String username);

    /** Called once at startup; lets an implementation prepare files/tables. */
    void init();

    /** Called at shutdown to flush any buffered writes / close connections. */
    void close();
}
