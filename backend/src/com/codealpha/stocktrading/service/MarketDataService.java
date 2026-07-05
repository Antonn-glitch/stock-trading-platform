package com.codealpha.stocktrading.service;

import com.codealpha.stocktrading.dao.DataStore;
import com.codealpha.stocktrading.exception.StockNotFoundException;
import com.codealpha.stocktrading.model.Stock;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Simulates a basic stock market: a fixed universe of tickers whose prices
 * randomly walk up and down on a timer, the way a real market data feed
 * would push ticks - just without the real exchange behind it.
 *
 * The current prices held here in memory are the single live "source of
 * truth" while the server is running. They are periodically flushed to the
 * DataStore (file or PostgreSQL) for durability so prices survive a restart.
 */
public class MarketDataService {

    private static final double MAX_TICK_MOVE_PERCENT = 1.5; // +/- per tick
    private static final int TICK_INTERVAL_SECONDS = 3;
    private static final int PERSIST_EVERY_N_TICKS = 5;

    private final DataStore dataStore;
    private final Map<String, Stock> stocksBySymbol = new LinkedHashMap<>();
    private final Random random = new Random();
    private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "market-data-ticker");
        t.setDaemon(true);
        return t;
    });
    private int tickCount = 0;

    public MarketDataService(DataStore dataStore) {
        this.dataStore = dataStore;
        loadOrSeedStocks();
    }

    private void loadOrSeedStocks() {
        List<Stock> existing = dataStore.getAllStocks();
        if (!existing.isEmpty()) {
            for (Stock s : existing) {
                stocksBySymbol.put(s.getSymbol(), s);
            }
            return;
        }
        List<Stock> defaults = createDefaultUniverse();
        for (Stock s : defaults) {
            stocksBySymbol.put(s.getSymbol(), s);
        }
        dataStore.saveNewStocks(defaults);
    }

    private List<Stock> createDefaultUniverse() {
        List<Stock> defaults = new ArrayList<>();
        defaults.add(new Stock("AAPL", "Apple Inc.", 192.50));
        defaults.add(new Stock("MSFT", "Microsoft Corp.", 415.20));
        defaults.add(new Stock("GOOGL", "Alphabet Inc.", 168.40));
        defaults.add(new Stock("AMZN", "Amazon.com Inc.", 184.90));
        defaults.add(new Stock("TSLA", "Tesla Inc.", 248.75));
        defaults.add(new Stock("NVDA", "NVIDIA Corp.", 124.30));
        defaults.add(new Stock("META", "Meta Platforms Inc.", 512.60));
        defaults.add(new Stock("NFLX", "Netflix Inc.", 685.10));
        defaults.add(new Stock("INFY", "Infosys Ltd.", 1850.00));
        defaults.add(new Stock("TCS", "Tata Consultancy Services", 4120.00));
        return defaults;
    }

    /** Starts the background ticking thread. Call once at server startup. */
    public void start() {
        scheduler.scheduleAtFixedRate(this::tick, TICK_INTERVAL_SECONDS, TICK_INTERVAL_SECONDS, TimeUnit.SECONDS);
    }

    public void stop() {
        scheduler.shutdownNow();
    }

    private void tick() {
        for (Stock stock : stocksBySymbol.values()) {
            double movePercent = (random.nextDouble() * 2 - 1) * MAX_TICK_MOVE_PERCENT;
            double newPrice = stock.getCurrentPrice() * (1 + movePercent / 100.0);
            stock.updatePrice(newPrice);
        }
        tickCount++;
        if (tickCount % PERSIST_EVERY_N_TICKS == 0) {
            dataStore.persistStockPrices(new ArrayList<>(stocksBySymbol.values()));
        }
    }

    public List<Stock> getAllStocks() {
        return new ArrayList<>(stocksBySymbol.values());
    }

    public Stock getStock(String symbol) {
        Stock s = stocksBySymbol.get(symbol.toUpperCase());
        if (s == null) {
            throw new StockNotFoundException("No such stock symbol: " + symbol);
        }
        return s;
    }

    public boolean exists(String symbol) {
        return symbol != null && stocksBySymbol.containsKey(symbol.toUpperCase());
    }
}
