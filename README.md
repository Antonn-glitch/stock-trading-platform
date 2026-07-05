# CodeAlpha Internship – Task 2: Stock Trading Platform

A full-stack simulated stock trading platform with a live market feed,
buy/sell order execution, portfolio tracking, and performance history.

```
Frontend (HTML + CSS + JS)  ←── HTTP REST API ──→  Backend (Java)  ←──→  Storage (File / PostgreSQL)
```

---

## Quick Start (Default – File Storage, Zero Setup)

**Requirements:** JDK 11+ on your PATH (`java -version` must work).

```bash
# Linux / macOS
chmod +x run.sh
./run.sh

# Windows
run.bat
```

Then open **`frontend/index.html`** in any browser. The API runs at
`http://localhost:8080`. Register any username/password to begin — every
new account gets **$100,000** in virtual cash.

---

## Project Structure

```
stock-trading-platform/
├── run.sh / run.bat              ← compile + run scripts
│
├── backend/
│   ├── config.properties         ← server port, storage mode, DB credentials
│   ├── data/                     ← flat-file persistence (storage.mode=file)
│   ├── db/
│   │   └── schema.sql            ← PostgreSQL DDL (storage.mode=postgres)
│   ├── lib/                      ← drop postgresql-XX.jar here for Postgres mode
│   └── src/com/codealpha/stocktrading/
│       ├── Main.java             ← entry point, wires all services
│       ├── model/
│       │   ├── Stock.java
│       │   ├── User.java
│       │   ├── Holding.java
│       │   ├── Transaction.java
│       │   ├── PortfolioSnapshot.java
│       │   └── TransactionType.java (enum)
│       ├── dao/
│       │   ├── DataStore.java          ← persistence interface
│       │   ├── FileDataStore.java      ← flat-file implementation (default)
│       │   └── PostgresDataStore.java  ← PostgreSQL implementation (optional)
│       ├── service/
│       │   ├── MarketDataService.java  ← live price simulation
│       │   ├── UserService.java        ← auth & session tokens
│       │   ├── TradingService.java     ← buy/sell order execution
│       │   └── PortfolioService.java   ← valuation & performance history
│       ├── server/
│       │   └── ApiServer.java          ← HTTP REST endpoints
│       ├── util/
│       │   ├── PasswordUtil.java       ← salted SHA-256 hashing
│       │   └── JsonUtil.java           ← zero-dependency JSON read/write
│       └── exception/
│           ├── AuthenticationException.java
│           ├── UserAlreadyExistsException.java
│           ├── StockNotFoundException.java
│           ├── InsufficientFundsException.java
│           ├── InsufficientSharesException.java
│           └── InvalidRequestException.java
│
└── frontend/
    ├── index.html        ← single-page application shell
    ├── css/styles.css    ← dark-theme UI styles
    └── js/app.js         ← all client-side logic (API calls, rendering)
```

---

## OOP Design (Internship Requirement)

### Model Layer — Core Domain Objects

| Class | Responsibility |
|-------|---------------|
| `Stock` | Encapsulates price history & daily change; `updatePrice()` is the only write path — the price fields are private |
| `User` | Guards cash balance via `debit()`/`credit()`; never exposes the raw field for direct mutation |
| `Holding` | Tracks shares owned + weighted-average cost basis; `addShares()` recomputes avg automatically |
| `Transaction` | Immutable trade record (no setters) — the audit trail |
| `PortfolioSnapshot` | Immutable point-in-time net-worth record for the performance chart |
| `TransactionType` | `enum` — forces BUY/SELL to be compile-time safe |

### Service Layer — Business Logic

| Service | Responsibility |
|---------|---------------|
| `MarketDataService` | Seeds the 10-stock universe, runs the random-walk price tick on a background thread, exposes the live price to all other services |
| `UserService` | Registration (password hashing), login (session tokens), token resolution |
| `TradingService` | Validates and executes buy/sell orders atomically — per-user locking prevents race conditions |
| `PortfolioService` | Computes live valuation and P&L; schedules periodic portfolio snapshots for the performance chart |

### Persistence Layer — Strategy / Dependency Inversion

`DataStore` is an interface. `Main.java` selects an implementation at startup from `config.properties` — the services never know which one is active:

```
DataStore (interface)
├── FileDataStore      → pipe-delimited text files, zero setup
└── PostgresDataStore  → JDBC, full SQL, see schema.sql
```

### Server Layer

`ApiServer` maps HTTP verbs + paths to service calls using `com.sun.net.httpserver` (built into JDK — no external framework). A shared `handler()` wrapper translates every domain exception to the correct HTTP status code.

---

## REST API Reference

All endpoints are at `http://localhost:8080/api`.  
Protected endpoints require `Authorization: Bearer <token>`.

| Method | Path | Auth | Description |
|--------|------|------|-------------|
| POST | `/api/register` | — | Create account (`username`, `password`, `fullName`) |
| POST | `/api/login` | — | Login → returns `token` |
| POST | `/api/logout` | ✓ | Invalidate session |
| GET | `/api/stocks` | — | Live market data for all 10 stocks |
| POST | `/api/buy` | ✓ | Buy shares (`symbol`, `quantity`) |
| POST | `/api/sell` | ✓ | Sell shares (`symbol`, `quantity`) |
| GET | `/api/portfolio` | ✓ | Holdings, P&L, account totals |
| GET | `/api/portfolio/history` | ✓ | Time-series snapshots for chart |
| GET | `/api/transactions` | ✓ | Full trade history |

---

## Optional: PostgreSQL Setup

1. Install PostgreSQL and create a database:
   ```sql
   CREATE DATABASE stocktrading;
   ```

2. Run the schema:
   ```bash
   psql -U postgres -d stocktrading -f backend/db/schema.sql
   ```

3. Download the [PostgreSQL JDBC driver](https://jdbc.postgresql.org/download/) jar
   and place it in `backend/lib/`.

4. Edit `backend/config.properties`:
   ```properties
   storage.mode=postgres
   db.url=jdbc:postgresql://localhost:5432/stocktrading
   db.user=postgres
   db.password=your_password
   ```

5. Run normally:
   ```bash
   ./run.sh
   ```

---

## Features Implemented

- ✅ Simulated live market — 10 stocks with random-walk prices updated every 3 s
- ✅ Market data display — price, daily change $, daily change %, sparkline trend
- ✅ Buy / Sell order execution with validation
- ✅ Portfolio view — holdings, average cost, current value, unrealized P&L
- ✅ Performance chart — total account value plotted over time
- ✅ Full transaction history
- ✅ OOP model/service/dao layered architecture
- ✅ File I/O persistence (default) with optional PostgreSQL backend
- ✅ Salted password hashing (SHA-256)
- ✅ Session token auth
- ✅ Dark-themed GUI with live-flash price updates and sparklines
- ✅ No external libraries — compiles with plain `javac`

---

*CodeAlpha Internship — Java Programming Track — Task 2*
