package com.codealpha.stocktrading.service;

import com.codealpha.stocktrading.dao.DataStore;
import com.codealpha.stocktrading.exception.InsufficientFundsException;
import com.codealpha.stocktrading.exception.InsufficientSharesException;
import com.codealpha.stocktrading.exception.InvalidRequestException;
import com.codealpha.stocktrading.model.Holding;
import com.codealpha.stocktrading.model.Stock;
import com.codealpha.stocktrading.model.Transaction;
import com.codealpha.stocktrading.model.TransactionType;
import com.codealpha.stocktrading.model.User;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Executes buy/sell orders against the simulated market. This is the heart
 * of the "buy/sell operations" requirement: every trade here is one atomic
 * unit of work that (1) validates the order, (2) moves cash, (3) updates the
 * user's holding, and (4) writes an immutable transaction record - in that
 * order, and only if every prior step succeeded.
 *
 * Each user has their own lock object so two different users can trade
 * concurrently, but two requests for the *same* user are serialized to
 * prevent race conditions like double-spending cash on simultaneous buys.
 */
public class TradingService {

    private final DataStore dataStore;
    private final MarketDataService marketDataService;
    private final UserService userService;
    private final PortfolioService portfolioService;
    private final Map<String, Object> perUserLocks = new ConcurrentHashMap<>();

    public TradingService(DataStore dataStore, MarketDataService marketDataService,
                           UserService userService, PortfolioService portfolioService) {
        this.dataStore = dataStore;
        this.marketDataService = marketDataService;
        this.userService = userService;
        this.portfolioService = portfolioService;
    }

    public Transaction buy(String username, String symbol, int quantity) {
        if (quantity <= 0) throw new InvalidRequestException("Quantity must be a positive whole number");
        Stock stock = marketDataService.getStock(symbol);
        User user = userService.getUser(username);

        synchronized (lockFor(username)) {
            double cost = Math.round(quantity * stock.getCurrentPrice() * 100.0) / 100.0;
            if (cost > user.getCashBalance()) {
                throw new InsufficientFundsException(String.format(
                        "Insufficient funds: order costs %.2f but available cash is %.2f", cost, user.getCashBalance()));
            }
            user.debit(cost);
            dataStore.updateUserCash(username, user.getCashBalance());

            Map<String, Holding> holdings = dataStore.getHoldings(username);
            Holding holding = holdings.get(stock.getSymbol());
            if (holding == null) {
                holding = new Holding(stock.getSymbol(), quantity, stock.getCurrentPrice());
            } else {
                holding.addShares(quantity, stock.getCurrentPrice());
            }
            dataStore.upsertHolding(username, holding);

            Transaction tx = recordTransaction(username, stock.getSymbol(), TransactionType.BUY,
                    quantity, stock.getCurrentPrice());
            portfolioService.recordSnapshot(username);
            return tx;
        }
    }

    public Transaction sell(String username, String symbol, int quantity) {
        if (quantity <= 0) throw new InvalidRequestException("Quantity must be a positive whole number");
        Stock stock = marketDataService.getStock(symbol);
        User user = userService.getUser(username);

        synchronized (lockFor(username)) {
            Map<String, Holding> holdings = dataStore.getHoldings(username);
            Holding holding = holdings.get(stock.getSymbol());
            if (holding == null || holding.getQuantity() < quantity) {
                int owned = holding == null ? 0 : holding.getQuantity();
                throw new InsufficientSharesException(String.format(
                        "Cannot sell %d shares of %s - you only own %d", quantity, stock.getSymbol(), owned));
            }
            double proceeds = Math.round(quantity * stock.getCurrentPrice() * 100.0) / 100.0;

            holding.removeShares(quantity);
            if (holding.isEmpty()) {
                dataStore.deleteHolding(username, stock.getSymbol());
            } else {
                dataStore.upsertHolding(username, holding);
            }

            user.credit(proceeds);
            dataStore.updateUserCash(username, user.getCashBalance());

            Transaction tx = recordTransaction(username, stock.getSymbol(), TransactionType.SELL,
                    quantity, stock.getCurrentPrice());
            portfolioService.recordSnapshot(username);
            return tx;
        }
    }

    private Transaction recordTransaction(String username, String symbol, TransactionType type,
                                           int quantity, double price) {
        Transaction tx = new Transaction(UUID.randomUUID().toString(), username, symbol, type,
                quantity, price, LocalDateTime.now());
        dataStore.addTransaction(tx);
        return tx;
    }

    private Object lockFor(String username) {
        return perUserLocks.computeIfAbsent(username, k -> new Object());
    }

    public List<Transaction> getTransactionsForUser(String username) {
        return dataStore.getTransactions(username);
    }
}
