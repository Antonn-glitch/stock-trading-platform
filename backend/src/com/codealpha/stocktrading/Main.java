package com.codealpha.stocktrading;

import com.codealpha.stocktrading.dao.DataStore;
import com.codealpha.stocktrading.dao.FileDataStore;
import com.codealpha.stocktrading.dao.PostgresDataStore;
import com.codealpha.stocktrading.server.ApiServer;
import com.codealpha.stocktrading.service.MarketDataService;
import com.codealpha.stocktrading.service.PortfolioService;
import com.codealpha.stocktrading.service.TradingService;
import com.codealpha.stocktrading.service.UserService;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Properties;
import java.util.concurrent.Executors;
import java.util.logging.Logger;

/**
 * Application entry point. Reads backend/config.properties, constructs every
 * object in dependency order, registers HTTP routes, and starts the server.
 *
 * To run without arguments:
 *   java -cp out com.codealpha.stocktrading.Main
 *
 * It will serve the REST API on http://localhost:8080 by default.
 * Open frontend/index.html in any browser to use the GUI.
 *
 * Storage mode is controlled by config.properties:
 *   storage.mode=file     (default - zero setup, data/ folder next to the jar)
 *   storage.mode=postgres (optional - fill in db.* properties and run db/schema.sql first)
 */
public class Main {

    private static final Logger LOG = Logger.getLogger(Main.class.getName());

    public static void main(String[] args) throws IOException {
        Properties config = loadConfig();

        int port = Integer.parseInt(config.getProperty("server.port", "8080"));
        String storageMode = config.getProperty("storage.mode", "file");
        LOG.info("Storage mode: " + storageMode);

        // ---- 1. Persistence layer
        DataStore dataStore;
        if ("postgres".equalsIgnoreCase(storageMode)) {
            String url      = config.getProperty("db.url",      "jdbc:postgresql://localhost:5432/stocktrading");
            String dbUser   = config.getProperty("db.user",     "postgres");
            String dbPass   = config.getProperty("db.password", "Harry");
            dataStore = new PostgresDataStore(url, dbUser, dbPass);
        } else {
            String dataDir = config.getProperty("data.dir", "backend/data");
            dataStore = new FileDataStore(dataDir);
        }
        dataStore.init();

        // ---- 2. Services (bottom-up so every dependency exists before it's passed in)
        UserService       userService       = new UserService(dataStore);
        MarketDataService marketDataService = new MarketDataService(dataStore);
        PortfolioService  portfolioService  = new PortfolioService(dataStore, marketDataService, userService);
        TradingService    tradingService    = new TradingService(dataStore, marketDataService,
                                                                  userService, portfolioService);

        // ---- 3. Background workers
        marketDataService.start();   // starts the 3-second price-tick thread
        portfolioService.start();    // starts the 30-second portfolio-snapshot thread

        // ---- 4. HTTP server
        HttpServer httpServer = HttpServer.create(new InetSocketAddress(port), 0);
        httpServer.setExecutor(Executors.newCachedThreadPool());

        ApiServer apiServer = new ApiServer(userService, marketDataService, tradingService, portfolioService);
        apiServer.registerRoutes(httpServer);

        httpServer.start();
        LOG.info("==========================================================");
        LOG.info("  CodeAlpha Stock Trading Platform is RUNNING");
        LOG.info("  API base: http://localhost:" + port + "/api");
        LOG.info("  Open frontend/index.html in your browser to trade.");
        LOG.info("==========================================================");

        // ---- 5. Clean shutdown hook
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            LOG.info("Shutting down...");
            marketDataService.stop();
            portfolioService.stop();
            dataStore.close();
            httpServer.stop(1);
            LOG.info("Shutdown complete.");
        }, "shutdown-hook"));
    }

    private static Properties loadConfig() {
        Properties props = new Properties();
        // Defaults
        props.setProperty("server.port",   "8080");
        props.setProperty("storage.mode",  "file");
        props.setProperty("data.dir",      "backend/data");

        // Try to load from file
        String[] candidates = {
            "backend/config.properties",
            "config.properties"
        };
        for (String path : candidates) {
            if (Files.exists(Paths.get(path))) {
                try (InputStream is = Files.newInputStream(Paths.get(path))) {
                    props.load(is);
                    LOG.info("Loaded config from " + path);
                    return props;
                } catch (IOException e) {
                    LOG.warning("Could not load " + path + ": " + e.getMessage());
                }
            }
        }
        // Also try classpath
        try (InputStream is = Main.class.getResourceAsStream("/config.properties")) {
            if (is != null) { props.load(is); LOG.info("Loaded config from classpath"); }
        } catch (IOException e) {
            LOG.warning("Could not load classpath config: " + e.getMessage());
        }
        return props;
    }
}
