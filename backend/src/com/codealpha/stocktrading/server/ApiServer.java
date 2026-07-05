package com.codealpha.stocktrading.server;

import com.codealpha.stocktrading.exception.AuthenticationException;
import com.codealpha.stocktrading.exception.InsufficientFundsException;
import com.codealpha.stocktrading.exception.InsufficientSharesException;
import com.codealpha.stocktrading.exception.InvalidRequestException;
import com.codealpha.stocktrading.exception.StockNotFoundException;
import com.codealpha.stocktrading.exception.UserAlreadyExistsException;
import com.codealpha.stocktrading.model.PortfolioSnapshot;
import com.codealpha.stocktrading.model.Stock;
import com.codealpha.stocktrading.model.Transaction;
import com.codealpha.stocktrading.model.User;
import com.codealpha.stocktrading.service.PortfolioService;
import com.codealpha.stocktrading.service.TradingService;
import com.codealpha.stocktrading.service.MarketDataService;
import com.codealpha.stocktrading.service.UserService;
import com.codealpha.stocktrading.util.JsonUtil;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * REST API server built on com.sun.net.httpserver (built into the JDK -
 * zero external framework needed). Every route is wrapped by the shared
 * {@link #handler(Route)} which translates domain exceptions to the correct
 * HTTP status codes and always emits JSON, so handlers stay clean.
 *
 * CORS headers are added to every response so the HTML frontend can call
 * this server from any origin (file://, localhost:any-port, etc.).
 */
public class ApiServer {

    private final UserService userService;
    private final MarketDataService marketDataService;
    private final TradingService tradingService;
    private final PortfolioService portfolioService;

    public ApiServer(UserService userService, MarketDataService marketDataService,
                     TradingService tradingService, PortfolioService portfolioService) {
        this.userService = userService;
        this.marketDataService = marketDataService;
        this.tradingService = tradingService;
        this.portfolioService = portfolioService;
    }

    public void registerRoutes(HttpServer server) {
        server.createContext("/api/register",          handler(this::handleRegister));
        server.createContext("/api/login",             handler(this::handleLogin));
        server.createContext("/api/logout",            handler(this::handleLogout));
        server.createContext("/api/stocks",            handler(this::handleStocks));
        server.createContext("/api/buy",               handler(this::handleBuy));
        server.createContext("/api/sell",              handler(this::handleSell));
        server.createContext("/api/portfolio",         handler(this::handlePortfolio));
        server.createContext("/api/portfolio/history", handler(this::handlePortfolioHistory));
        server.createContext("/api/transactions",      handler(this::handleTransactions));
    }

    // ============================================================ ROUTES

    private void handleRegister(HttpExchange ex) throws IOException {
        requireMethod(ex, "POST");
        Map<String, Object> body = readJsonBody(ex);
        String username = stringField(body, "username");
        String password = stringField(body, "password");
        String fullName = body.getOrDefault("fullName", "").toString();
        User user = userService.register(username, password, fullName);
        sendJson(ex, 201, JsonUtil.obj(
                "message", "Account created successfully",
                "username", user.getUsername(),
                "startingCash", user.getCashBalance()
        ));
    }

    private void handleLogin(HttpExchange ex) throws IOException {
        requireMethod(ex, "POST");
        Map<String, Object> body = readJsonBody(ex);
        String username = stringField(body, "username");
        String password = stringField(body, "password");
        String token = userService.login(username, password);
        User user = userService.getUser(username);
        sendJson(ex, 200, JsonUtil.obj(
                "token", token,
                "username", user.getUsername(),
                "fullName", user.getFullName(),
                "cashBalance", user.getCashBalance()
        ));
    }

    private void handleLogout(HttpExchange ex) throws IOException {
        requireMethod(ex, "POST");
        String token = bearerToken(ex);
        userService.logout(token);
        sendJson(ex, 200, JsonUtil.obj("message", "Logged out"));
    }

    private void handleStocks(HttpExchange ex) throws IOException {
        requireMethod(ex, "GET");
        List<Object> rows = new ArrayList<>();
        for (Stock s : marketDataService.getAllStocks()) {
            rows.add(JsonUtil.obj(
                    "symbol",           s.getSymbol(),
                    "companyName",      s.getCompanyName(),
                    "currentPrice",     s.getCurrentPrice(),
                    "previousPrice",    s.getPreviousPrice(),
                    "openPrice",        s.getOpenPrice(),
                    "dayChangeAmount",  s.getDayChangeAmount(),
                    "dayChangePercent", s.getDayChangePercent(),
                    "history",          s.getHistory()
            ));
        }
        sendJson(ex, 200, rows);
    }

    private void handleBuy(HttpExchange ex) throws IOException {
        requireMethod(ex, "POST");
        String username = userService.resolveToken(bearerToken(ex));
        Map<String, Object> body = readJsonBody(ex);
        String symbol   = stringField(body, "symbol");
        int    quantity = intField(body, "quantity");
        Transaction tx  = tradingService.buy(username, symbol, quantity);
        sendJson(ex, 200, txJson(tx, "Buy order executed successfully"));
    }

    private void handleSell(HttpExchange ex) throws IOException {
        requireMethod(ex, "POST");
        String username = userService.resolveToken(bearerToken(ex));
        Map<String, Object> body = readJsonBody(ex);
        String symbol   = stringField(body, "symbol");
        int    quantity = intField(body, "quantity");
        Transaction tx  = tradingService.sell(username, symbol, quantity);
        sendJson(ex, 200, txJson(tx, "Sell order executed successfully"));
    }

    private void handlePortfolio(HttpExchange ex) throws IOException {
        requireMethod(ex, "GET");
        String username = userService.resolveToken(bearerToken(ex));
        sendJson(ex, 200, portfolioService.getPortfolioSummary(username));
    }

    private void handlePortfolioHistory(HttpExchange ex) throws IOException {
        requireMethod(ex, "GET");
        String username = userService.resolveToken(bearerToken(ex));
        List<Object> rows = new ArrayList<>();
        for (PortfolioSnapshot s : portfolioService.getPerformanceHistory(username)) {
            rows.add(JsonUtil.obj(
                    "timestamp",     s.getTimestampFormatted(),
                    "cashBalance",   s.getCashBalance(),
                    "holdingsValue", s.getHoldingsValue(),
                    "totalValue",    s.getTotalValue()
            ));
        }
        sendJson(ex, 200, rows);
    }

    private void handleTransactions(HttpExchange ex) throws IOException {
        requireMethod(ex, "GET");
        String username = userService.resolveToken(bearerToken(ex));
        List<Object> rows = new ArrayList<>();
        for (Transaction t : tradingService.getTransactionsForUser(username)) {
            rows.add(txJson(t, null));
        }
        sendJson(ex, 200, rows);
    }

    // =========================================================== HELPERS

    private static Map<String, Object> txJson(Transaction t, String message) {
        Map<String, Object> map = new LinkedHashMap<>();
        if (message != null) map.put("message", message);
        map.put("id",           t.getId());
        map.put("symbol",       t.getSymbol());
        map.put("type",         t.getType().name());
        map.put("quantity",     t.getQuantity());
        map.put("pricePerUnit", t.getPricePerUnit());
        map.put("totalAmount",  t.getTotalAmount());
        map.put("timestamp",    t.getTimestampFormatted());
        return map;
    }

    // ===================================================== HTTP PLUMBING

    @FunctionalInterface
    private interface Route {
        void handle(HttpExchange ex) throws IOException;
    }

    private HttpHandler handler(Route route) {
        return ex -> {
            try {
                applyCors(ex);
                if ("OPTIONS".equalsIgnoreCase(ex.getRequestMethod())) {
                    ex.sendResponseHeaders(204, -1);
                    return;
                }
                route.handle(ex);
            } catch (AuthenticationException e) {
                sendJson(ex, 401, JsonUtil.obj("error", e.getMessage()));
            } catch (UserAlreadyExistsException e) {
                sendJson(ex, 409, JsonUtil.obj("error", e.getMessage()));
            } catch (StockNotFoundException e) {
                sendJson(ex, 404, JsonUtil.obj("error", e.getMessage()));
            } catch (InsufficientFundsException | InsufficientSharesException | InvalidRequestException e) {
                sendJson(ex, 400, JsonUtil.obj("error", e.getMessage()));
            } catch (MethodNotAllowedException e) {
                sendJson(ex, 405, JsonUtil.obj("error", e.getMessage()));
            } catch (Exception e) {
                sendJson(ex, 500, JsonUtil.obj("error", "Server error: " + e.getMessage()));
                e.printStackTrace();
            } finally {
                ex.close();
            }
        };
    }

    private static class MethodNotAllowedException extends RuntimeException {
        MethodNotAllowedException(String msg) { super(msg); }
    }

    private static void requireMethod(HttpExchange ex, String method) {
        if (!method.equalsIgnoreCase(ex.getRequestMethod()))
            throw new MethodNotAllowedException(method + " required on " + ex.getRequestURI().getPath());
    }

    private static void applyCors(HttpExchange ex) {
        ex.getResponseHeaders().add("Access-Control-Allow-Origin",  "*");
        ex.getResponseHeaders().add("Access-Control-Allow-Methods", "GET, POST, OPTIONS");
        ex.getResponseHeaders().add("Access-Control-Allow-Headers", "Content-Type, Authorization");
    }

    private static String bearerToken(HttpExchange ex) {
        String h = ex.getRequestHeaders().getFirst("Authorization");
        return (h != null && h.startsWith("Bearer ")) ? h.substring(7).trim() : null;
    }

    private static Map<String, Object> readJsonBody(HttpExchange ex) throws IOException {
        try (InputStream is = ex.getRequestBody()) {
            ByteArrayOutputStream buf = new ByteArrayOutputStream();
            byte[] chunk = new byte[4096];
            int n;
            while ((n = is.read(chunk)) != -1) buf.write(chunk, 0, n);
            String raw = buf.toString(StandardCharsets.UTF_8);
            if (raw.isBlank()) return Map.of();
            return JsonUtil.parseObject(raw);
        } catch (IllegalArgumentException e) {
            throw new InvalidRequestException("Malformed JSON body");
        }
    }

    private static String stringField(Map<String, Object> body, String key) {
        Object v = body.get(key);
        if (v == null) throw new InvalidRequestException("Missing field: " + key);
        return v.toString().trim();
    }

    private static int intField(Map<String, Object> body, String key) {
        Object v = body.get(key);
        if (v == null) throw new InvalidRequestException("Missing field: " + key);
        if (v instanceof Number) return ((Number) v).intValue();
        try { return Integer.parseInt(v.toString().trim()); }
        catch (NumberFormatException e) {
            throw new InvalidRequestException("'" + key + "' must be a whole number");
        }
    }

    private static void sendJson(HttpExchange ex, int status, Object payload) throws IOException {
        byte[] bytes = JsonUtil.write(payload).getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        ex.sendResponseHeaders(status, bytes.length);
        try (OutputStream os = ex.getResponseBody()) { os.write(bytes); }
    }
}
