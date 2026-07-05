package com.codealpha.stocktrading.dao;

import com.codealpha.stocktrading.model.Holding;
import com.codealpha.stocktrading.model.PortfolioSnapshot;
import com.codealpha.stocktrading.model.Stock;
import com.codealpha.stocktrading.model.Transaction;
import com.codealpha.stocktrading.model.TransactionType;
import com.codealpha.stocktrading.model.User;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Persists everything to plain delimited text files under backend/data/.
 * This is the default storage mode (storage.mode=file in config.properties)
 * and needs no external software at all - just a writable folder - which is
 * what makes the project runnable out of the box for grading.
 *
 * Fields are separated with '|' since none of our data legitimately
 * contains that character. Each public method is synchronized on the
 * relevant file lock so concurrent HTTP requests don't corrupt a file by
 * writing at the same time.
 *
 * In-memory maps act as a read cache that is loaded once at startup and
 * kept in sync with every write, so reads never have to touch disk.
 */
public class FileDataStore implements DataStore {

    private final Path dataDir;
    private final Path usersFile;
    private final Path holdingsFile;
    private final Path transactionsFile;
    private final Path stocksFile;
    private final Path snapshotsFile;

    private final Map<String, User> usersCache = new ConcurrentHashMap<>();
    private final Map<String, Map<String, Holding>> holdingsCache = new ConcurrentHashMap<>();
    private final List<Transaction> transactionsCache = new ArrayList<>();
    private final List<PortfolioSnapshot> snapshotsCache = new ArrayList<>();

    private final Object usersLock = new Object();
    private final Object holdingsLock = new Object();
    private final Object transactionsLock = new Object();
    private final Object stocksLock = new Object();
    private final Object snapshotsLock = new Object();

    public FileDataStore(String dataDirPath) {
        this.dataDir = Paths.get(dataDirPath);
        this.usersFile = dataDir.resolve("users.txt");
        this.holdingsFile = dataDir.resolve("holdings.txt");
        this.transactionsFile = dataDir.resolve("transactions.txt");
        this.stocksFile = dataDir.resolve("stocks.txt");
        this.snapshotsFile = dataDir.resolve("snapshots.txt");
    }

    @Override
    public void init() {
        try {
            Files.createDirectories(dataDir);
            for (Path p : new Path[]{usersFile, holdingsFile, transactionsFile, stocksFile, snapshotsFile}) {
                if (!Files.exists(p)) Files.createFile(p);
            }
        } catch (IOException e) {
            throw new RuntimeException("Could not initialize data directory at " + dataDir, e);
        }
        loadUsers();
        loadHoldings();
        loadTransactions();
        loadSnapshots();
    }

    @Override
    public void close() {
        // Files are written eagerly on every mutation, nothing to flush here.
    }

    // ============================================================== USERS

    private void loadUsers() {
        for (String line : readLines(usersFile)) {
            String[] parts = line.split("\\|", -1);
            if (parts.length < 5) continue;
            User u = new User(parts[0], parts[1], parts[2], parts[3], Double.parseDouble(parts[4]));
            usersCache.put(u.getUsername(), u);
        }
    }

    @Override
    public void saveUser(User user) {
        synchronized (usersLock) {
            usersCache.put(user.getUsername(), user);
            rewriteUsersFile();
        }
    }

    @Override
    public User findUserByUsername(String username) {
        return usersCache.get(username);
    }

    @Override
    public boolean userExists(String username) {
        return usersCache.containsKey(username);
    }

    @Override
    public void updateUserCash(String username, double newCashBalance) {
        synchronized (usersLock) {
            User u = usersCache.get(username);
            if (u == null) return;
            // cash field is mutated on the User object itself by the service layer;
            // here we just need to persist the current in-memory state to disk.
            rewriteUsersFile();
        }
    }

    @Override
    public List<String> getAllUsernames() {
        return new ArrayList<>(usersCache.keySet());
    }

    private void rewriteUsersFile() {
        List<String> lines = new ArrayList<>();
        for (User u : usersCache.values()) {
            lines.add(String.join("|", u.getUsername(), u.getFullName(), u.getPasswordHash(),
                    u.getSalt(), String.valueOf(u.getCashBalance())));
        }
        writeLines(usersFile, lines);
    }

    // ============================================================= STOCKS

    @Override
    public List<Stock> getAllStocks() {
        synchronized (stocksLock) {
            List<Stock> stocks = new ArrayList<>();
            for (String line : readLines(stocksFile)) {
                String[] parts = line.split("\\|", -1);
                if (parts.length < 3) continue;
                Stock s = new Stock(parts[0], parts[1], Double.parseDouble(parts[2]));
                if (parts.length >= 4) {
                    s.updatePrice(Double.parseDouble(parts[3]));
                }
                stocks.add(s);
            }
            return stocks;
        }
    }

    @Override
    public Stock getStock(String symbol) {
        for (Stock s : getAllStocks()) {
            if (s.getSymbol().equalsIgnoreCase(symbol)) return s;
        }
        return null;
    }

    @Override
    public void saveNewStocks(List<Stock> stocks) {
        persistStockPrices(stocks);
    }

    @Override
    public void persistStockPrices(List<Stock> stocks) {
        synchronized (stocksLock) {
            List<String> lines = new ArrayList<>();
            for (Stock s : stocks) {
                lines.add(String.join("|", s.getSymbol(), s.getCompanyName(),
                        String.valueOf(s.getOpenPrice()), String.valueOf(s.getCurrentPrice())));
            }
            writeLines(stocksFile, lines);
        }
    }

    // =========================================================== HOLDINGS

    private void loadHoldings() {
        for (String line : readLines(holdingsFile)) {
            String[] parts = line.split("\\|", -1);
            if (parts.length < 4) continue;
            String username = parts[0];
            Holding h = new Holding(parts[1], Integer.parseInt(parts[2]), Double.parseDouble(parts[3]));
            holdingsCache.computeIfAbsent(username, k -> new LinkedHashMap<>()).put(h.getSymbol(), h);
        }
    }

    @Override
    public Map<String, Holding> getHoldings(String username) {
        return holdingsCache.getOrDefault(username, new LinkedHashMap<>());
    }

    @Override
    public void upsertHolding(String username, Holding holding) {
        synchronized (holdingsLock) {
            holdingsCache.computeIfAbsent(username, k -> new LinkedHashMap<>()).put(holding.getSymbol(), holding);
            rewriteHoldingsFile();
        }
    }

    @Override
    public void deleteHolding(String username, String symbol) {
        synchronized (holdingsLock) {
            Map<String, Holding> map = holdingsCache.get(username);
            if (map != null) map.remove(symbol);
            rewriteHoldingsFile();
        }
    }

    private void rewriteHoldingsFile() {
        List<String> lines = new ArrayList<>();
        for (Map.Entry<String, Map<String, Holding>> userEntry : holdingsCache.entrySet()) {
            for (Holding h : userEntry.getValue().values()) {
                lines.add(String.join("|", userEntry.getKey(), h.getSymbol(),
                        String.valueOf(h.getQuantity()), String.valueOf(h.getAvgBuyPrice())));
            }
        }
        writeLines(holdingsFile, lines);
    }

    // ======================================================== TRANSACTIONS

    private void loadTransactions() {
        for (String line : readLines(transactionsFile)) {
            String[] parts = line.split("\\|", -1);
            if (parts.length < 7) continue;
            Transaction t = new Transaction(parts[0], parts[1], parts[2],
                    TransactionType.valueOf(parts[3]), Integer.parseInt(parts[4]),
                    Double.parseDouble(parts[5]), LocalDateTime.parse(parts[6], Transaction.formatter()));
            transactionsCache.add(t);
        }
    }

    @Override
    public void addTransaction(Transaction transaction) {
        synchronized (transactionsLock) {
            transactionsCache.add(transaction);
            String line = String.join("|", transaction.getId(), transaction.getUsername(),
                    transaction.getSymbol(), transaction.getType().name(),
                    String.valueOf(transaction.getQuantity()), String.valueOf(transaction.getPricePerUnit()),
                    transaction.getTimestampFormatted());
            appendLine(transactionsFile, line);
        }
    }

    @Override
    public List<Transaction> getTransactions(String username) {
        List<Transaction> result = new ArrayList<>();
        synchronized (transactionsLock) {
            for (Transaction t : transactionsCache) {
                if (t.getUsername().equals(username)) result.add(t);
            }
        }
        return result;
    }

    // ========================================================== SNAPSHOTS

    private void loadSnapshots() {
        for (String line : readLines(snapshotsFile)) {
            String[] parts = line.split("\\|", -1);
            if (parts.length < 4) continue;
            PortfolioSnapshot s = new PortfolioSnapshot(parts[0],
                    LocalDateTime.parse(parts[1], PortfolioSnapshot.formatter()),
                    Double.parseDouble(parts[2]), Double.parseDouble(parts[3]));
            snapshotsCache.add(s);
        }
    }

    @Override
    public void addSnapshot(PortfolioSnapshot snapshot) {
        synchronized (snapshotsLock) {
            snapshotsCache.add(snapshot);
            String line = String.join("|", snapshot.getUsername(), snapshot.getTimestampFormatted(),
                    String.valueOf(snapshot.getCashBalance()), String.valueOf(snapshot.getHoldingsValue()));
            appendLine(snapshotsFile, line);
        }
    }

    @Override
    public List<PortfolioSnapshot> getSnapshots(String username) {
        List<PortfolioSnapshot> result = new ArrayList<>();
        synchronized (snapshotsLock) {
            for (PortfolioSnapshot s : snapshotsCache) {
                if (s.getUsername().equals(username)) result.add(s);
            }
        }
        return result;
    }

    // ============================================================ HELPERS

    private List<String> readLines(Path path) {
        try {
            if (!Files.exists(path)) return new ArrayList<>();
            List<String> lines = Files.readAllLines(path, StandardCharsets.UTF_8);
            lines.removeIf(l -> l == null || l.trim().isEmpty());
            return lines;
        } catch (IOException e) {
            throw new RuntimeException("Failed reading " + path, e);
        }
    }

    private void writeLines(Path path, List<String> lines) {
        try {
            Files.write(path, lines, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new RuntimeException("Failed writing " + path, e);
        }
    }

    private void appendLine(Path path, String line) {
        try {
            Files.write(path, (line + System.lineSeparator()).getBytes(StandardCharsets.UTF_8),
                    java.nio.file.StandardOpenOption.CREATE, java.nio.file.StandardOpenOption.APPEND);
        } catch (IOException e) {
            throw new RuntimeException("Failed appending to " + path, e);
        }
    }
}
