package com.codealpha.stocktrading.dao;

import com.codealpha.stocktrading.model.Holding;
import com.codealpha.stocktrading.model.PortfolioSnapshot;
import com.codealpha.stocktrading.model.Stock;
import com.codealpha.stocktrading.model.Transaction;
import com.codealpha.stocktrading.model.TransactionType;
import com.codealpha.stocktrading.model.User;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Optional PostgreSQL-backed DataStore. Activate it by setting
 * storage.mode=postgres in backend/config.properties.
 *
 * Setup (see backend/README.md for the full walkthrough):
 *   1. Create a database and run backend/db/schema.sql against it.
 *   2. Download the PostgreSQL JDBC driver jar and place it in backend/lib/.
 *   3. Fill in db.url / db.user / db.password in config.properties.
 *
 * This class only uses the standard java.sql.* API (part of the JDK), so the
 * project still compiles without the driver jar present - the jar is only
 * needed on the runtime classpath, when storage.mode=postgres is actually used.
 *
 * Each method opens a short-lived JDBC connection via try-with-resources
 * rather than holding one shared Connection, which keeps the class simple
 * and safe under concurrent HTTP requests without needing a connection pool.
 * For a larger deployment, swapping in a pool (e.g. HikariCP) here would be
 * the natural next step.
 */
public class PostgresDataStore implements DataStore {

    private final String url;
    private final String user;
    private final String password;

    public PostgresDataStore(String url, String user, String password) {
        this.url = url;
        this.user = user;
        this.password = password;
    }

    private Connection connect() throws SQLException {
        return DriverManager.getConnection(url, user, password);
    }

    @Override
    public void init() {
        // Schema is created by running backend/db/schema.sql manually (see README).
        // We just verify connectivity early so failures surface at startup.
        try (Connection c = connect()) {
            // connection successful
        } catch (SQLException e) {
            throw new RuntimeException("Could not connect to PostgreSQL at " + url +
                    ". Did you run db/schema.sql and add the JDBC driver jar to backend/lib? See backend/README.md.", e);
        }
    }

    @Override
    public void close() {
        // no pooled resources to release with the per-call connection strategy
    }

    // ============================================================== USERS

    @Override
    public void saveUser(User user) {
        String sql = "INSERT INTO users (username, full_name, password_hash, salt, cash_balance) " +
                "VALUES (?, ?, ?, ?, ?) " +
                "ON CONFLICT (username) DO UPDATE SET full_name = EXCLUDED.full_name, " +
                "password_hash = EXCLUDED.password_hash, salt = EXCLUDED.salt, cash_balance = EXCLUDED.cash_balance";
        try (Connection c = connect(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, user.getUsername());
            ps.setString(2, user.getFullName());
            ps.setString(3, user.getPasswordHash());
            ps.setString(4, user.getSalt());
            ps.setDouble(5, user.getCashBalance());
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new RuntimeException("Failed to save user " + user.getUsername(), e);
        }
    }

    @Override
    public User findUserByUsername(String username) {
        String sql = "SELECT username, full_name, password_hash, salt, cash_balance FROM users WHERE username = ?";
        try (Connection c = connect(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, username);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) return null;
                return new User(rs.getString(1), rs.getString(2), rs.getString(3),
                        rs.getString(4), rs.getDouble(5));
            }
        } catch (SQLException e) {
            throw new RuntimeException("Failed to look up user " + username, e);
        }
    }

    @Override
    public boolean userExists(String username) {
        return findUserByUsername(username) != null;
    }

    @Override
    public void updateUserCash(String username, double newCashBalance) {
        String sql = "UPDATE users SET cash_balance = ? WHERE username = ?";
        try (Connection c = connect(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setDouble(1, newCashBalance);
            ps.setString(2, username);
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new RuntimeException("Failed to update cash balance for " + username, e);
        }
    }

    @Override
    public List<String> getAllUsernames() {
        String sql = "SELECT username FROM users";
        List<String> result = new ArrayList<>();
        try (Connection c = connect(); PreparedStatement ps = c.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                result.add(rs.getString(1));
            }
        } catch (SQLException e) {
            throw new RuntimeException("Failed to list usernames", e);
        }
        return result;
    }

    // ============================================================= STOCKS

    @Override
    public List<Stock> getAllStocks() {
        String sql = "SELECT symbol, company_name, open_price, current_price FROM stocks ORDER BY symbol";
        List<Stock> stocks = new ArrayList<>();
        try (Connection c = connect(); PreparedStatement ps = c.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                Stock s = new Stock(rs.getString(1), rs.getString(2), rs.getDouble(3));
                s.updatePrice(rs.getDouble(4));
                stocks.add(s);
            }
        } catch (SQLException e) {
            throw new RuntimeException("Failed to load stocks", e);
        }
        return stocks;
    }

    @Override
    public Stock getStock(String symbol) {
        String sql = "SELECT symbol, company_name, open_price, current_price FROM stocks WHERE symbol = ?";
        try (Connection c = connect(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, symbol);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) return null;
                Stock s = new Stock(rs.getString(1), rs.getString(2), rs.getDouble(3));
                s.updatePrice(rs.getDouble(4));
                return s;
            }
        } catch (SQLException e) {
            throw new RuntimeException("Failed to load stock " + symbol, e);
        }
    }

    @Override
    public void saveNewStocks(List<Stock> stocks) {
        String sql = "INSERT INTO stocks (symbol, company_name, open_price, current_price) VALUES (?, ?, ?, ?) " +
                "ON CONFLICT (symbol) DO NOTHING";
        try (Connection c = connect(); PreparedStatement ps = c.prepareStatement(sql)) {
            for (Stock s : stocks) {
                ps.setString(1, s.getSymbol());
                ps.setString(2, s.getCompanyName());
                ps.setDouble(3, s.getOpenPrice());
                ps.setDouble(4, s.getCurrentPrice());
                ps.addBatch();
            }
            ps.executeBatch();
        } catch (SQLException e) {
            throw new RuntimeException("Failed to seed stocks", e);
        }
    }

    @Override
    public void persistStockPrices(List<Stock> stocks) {
        String sql = "UPDATE stocks SET current_price = ? WHERE symbol = ?";
        try (Connection c = connect(); PreparedStatement ps = c.prepareStatement(sql)) {
            for (Stock s : stocks) {
                ps.setDouble(1, s.getCurrentPrice());
                ps.setString(2, s.getSymbol());
                ps.addBatch();
            }
            ps.executeBatch();
        } catch (SQLException e) {
            throw new RuntimeException("Failed to persist stock prices", e);
        }
    }

    // =========================================================== HOLDINGS

    @Override
    public Map<String, Holding> getHoldings(String username) {
        String sql = "SELECT symbol, quantity, avg_buy_price FROM holdings WHERE username = ?";
        Map<String, Holding> result = new LinkedHashMap<>();
        try (Connection c = connect(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, username);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Holding h = new Holding(rs.getString(1), rs.getInt(2), rs.getDouble(3));
                    result.put(h.getSymbol(), h);
                }
            }
        } catch (SQLException e) {
            throw new RuntimeException("Failed to load holdings for " + username, e);
        }
        return result;
    }

    @Override
    public void upsertHolding(String username, Holding holding) {
        String sql = "INSERT INTO holdings (username, symbol, quantity, avg_buy_price) VALUES (?, ?, ?, ?) " +
                "ON CONFLICT (username, symbol) DO UPDATE SET quantity = EXCLUDED.quantity, " +
                "avg_buy_price = EXCLUDED.avg_buy_price";
        try (Connection c = connect(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, username);
            ps.setString(2, holding.getSymbol());
            ps.setInt(3, holding.getQuantity());
            ps.setDouble(4, holding.getAvgBuyPrice());
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new RuntimeException("Failed to save holding for " + username, e);
        }
    }

    @Override
    public void deleteHolding(String username, String symbol) {
        String sql = "DELETE FROM holdings WHERE username = ? AND symbol = ?";
        try (Connection c = connect(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, username);
            ps.setString(2, symbol);
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new RuntimeException("Failed to delete holding for " + username, e);
        }
    }

    // ======================================================== TRANSACTIONS

    @Override
    public void addTransaction(Transaction t) {
        String sql = "INSERT INTO transactions (id, username, symbol, type, quantity, price_per_unit, executed_at) " +
                "VALUES (?, ?, ?, ?, ?, ?, ?)";
        try (Connection c = connect(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, t.getId());
            ps.setString(2, t.getUsername());
            ps.setString(3, t.getSymbol());
            ps.setString(4, t.getType().name());
            ps.setInt(5, t.getQuantity());
            ps.setDouble(6, t.getPricePerUnit());
            ps.setTimestamp(7, Timestamp.valueOf(t.getTimestamp()));
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new RuntimeException("Failed to record transaction " + t.getId(), e);
        }
    }

    @Override
    public List<Transaction> getTransactions(String username) {
        String sql = "SELECT id, username, symbol, type, quantity, price_per_unit, executed_at " +
                "FROM transactions WHERE username = ? ORDER BY executed_at DESC";
        List<Transaction> result = new ArrayList<>();
        try (Connection c = connect(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, username);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    LocalDateTime ts = rs.getTimestamp(7).toLocalDateTime();
                    result.add(new Transaction(rs.getString(1), rs.getString(2), rs.getString(3),
                            TransactionType.valueOf(rs.getString(4)), rs.getInt(5), rs.getDouble(6), ts));
                }
            }
        } catch (SQLException e) {
            throw new RuntimeException("Failed to load transactions for " + username, e);
        }
        return result;
    }

    // ========================================================== SNAPSHOTS

    @Override
    public void addSnapshot(PortfolioSnapshot s) {
        String sql = "INSERT INTO portfolio_snapshots (username, snapshot_time, cash_balance, holdings_value) " +
                "VALUES (?, ?, ?, ?)";
        try (Connection c = connect(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, s.getUsername());
            ps.setTimestamp(2, Timestamp.valueOf(s.getTimestamp()));
            ps.setDouble(3, s.getCashBalance());
            ps.setDouble(4, s.getHoldingsValue());
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new RuntimeException("Failed to record portfolio snapshot for " + s.getUsername(), e);
        }
    }

    @Override
    public List<PortfolioSnapshot> getSnapshots(String username) {
        String sql = "SELECT username, snapshot_time, cash_balance, holdings_value " +
                "FROM portfolio_snapshots WHERE username = ? ORDER BY snapshot_time ASC";
        List<PortfolioSnapshot> result = new ArrayList<>();
        try (Connection c = connect(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, username);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    result.add(new PortfolioSnapshot(rs.getString(1), rs.getTimestamp(2).toLocalDateTime(),
                            rs.getDouble(3), rs.getDouble(4)));
                }
            }
        } catch (SQLException e) {
            throw new RuntimeException("Failed to load portfolio history for " + username, e);
        }
        return result;
    }
}
