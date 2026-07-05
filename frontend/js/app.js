// ============================================================
//  CodeAlpha Stock Trading Platform  –  app.js
//  All client-side logic: API calls, state, rendering, events
// ============================================================

const API = "http://localhost:8080/api";

/* ── State ─────────────────────────────────────────────────── */
const state = {
  token:      null,
  username:   null,
  fullName:   null,
  cashBalance: 0,
  stocks:     [],
  portfolio:  null,
  tradeModal: { symbol: null, type: "BUY" },
  pollTimer:  null,
  perfChart:  null,
};

/* ── DOM refs ───────────────────────────────────────────────── */
const $  = id => document.getElementById(id);
const $$ = sel => document.querySelectorAll(sel);

/* ── Bootstrap ─────────────────────────────────────────────── */
document.addEventListener("DOMContentLoaded", () => {
  bindAuth();
  bindNav();
  bindTradeModal();

  const saved = sessionStorage.getItem("stp_token");
  if (saved) {
    state.token    = sessionStorage.getItem("stp_token");
    state.username = sessionStorage.getItem("stp_username");
    state.fullName = sessionStorage.getItem("stp_fullname");
    state.cashBalance = parseFloat(sessionStorage.getItem("stp_cash") || "0");
    showApp();
  }
});

/* ── Auth ───────────────────────────────────────────────────── */
function bindAuth() {
  // Tab switch
  $$(".auth-tab").forEach(tab => {
    tab.addEventListener("click", () => {
      $$(".auth-tab").forEach(t => t.classList.remove("active"));
      tab.classList.add("active");
      $("login-form").classList.toggle("hidden", tab.dataset.tab !== "login");
      $("register-form").classList.toggle("hidden", tab.dataset.tab !== "register");
      $("auth-error").classList.add("hidden");
    });
  });

  $("btn-login").addEventListener("click", doLogin);
  $("btn-register").addEventListener("click", doRegister);
  $("btn-logout").addEventListener("click", doLogout);

  ["login-username","login-password"].forEach(id =>
    $(id).addEventListener("keydown", e => e.key === "Enter" && doLogin()));
  ["reg-username","reg-password","reg-fullname"].forEach(id =>
    $(id).addEventListener("keydown", e => e.key === "Enter" && doRegister()));
}

async function doLogin() {
  const username = $("login-username").value.trim();
  const password = $("login-password").value;
  if (!username || !password) return showAuthError("Please fill in all fields");

  setLoading("btn-login", true);
  try {
    const data = await apiPost("/login", { username, password });
    storeSession(data);
    showApp();
    showToast("success", "Welcome back!", `Logged in as ${data.fullName}`);
  } catch (e) {
    showAuthError(e.message);
  } finally {
    setLoading("btn-login", false);
  }
}

async function doRegister() {
  const username = $("reg-username").value.trim();
  const password = $("reg-password").value;
  const fullName = $("reg-fullname").value.trim();
  if (!username || !password) return showAuthError("Username and password are required");

  setLoading("btn-register", true);
  try {
    await apiPost("/register", { username, password, fullName });
    // Auto-login after registration
    const data = await apiPost("/login", { username, password });
    storeSession(data);
    showApp();
    showToast("success", "Account created!", `Welcome to the market, ${fullName || username}! You start with $100,000.`);
  } catch (e) {
    showAuthError(e.message);
  } finally {
    setLoading("btn-register", false);
  }
}

async function doLogout() {
  try { await apiPost("/logout", {}); } catch (_) {}
  clearSession();
  location.reload();
}

function storeSession(data) {
  state.token       = data.token;
  state.username    = data.username;
  state.fullName    = data.fullName;
  state.cashBalance = data.cashBalance;
  sessionStorage.setItem("stp_token",    data.token);
  sessionStorage.setItem("stp_username", data.username);
  sessionStorage.setItem("stp_fullname", data.fullName);
  sessionStorage.setItem("stp_cash",     data.cashBalance);
}

function clearSession() {
  state.token = state.username = state.fullName = null;
  ["stp_token","stp_username","stp_fullname","stp_cash"].forEach(k => sessionStorage.removeItem(k));
  if (state.pollTimer) clearInterval(state.pollTimer);
}

function showAuthError(msg) {
  const el = $("auth-error");
  el.textContent = msg;
  el.classList.remove("hidden");
}

/* ── App Shell ─────────────────────────────────────────────── */
function showApp() {
  $("auth-screen").classList.add("hidden");
  $("app-screen").classList.remove("hidden");
  $("nav-user-name").textContent = state.fullName || state.username;
  updateCashDisplay();
  switchPage("market");

  // Start live-polling market data every 3 s
  loadMarket();
  state.pollTimer = setInterval(loadMarket, 3000);
}

function updateCashDisplay() {
  $("nav-cash").textContent = fmt$(state.cashBalance);
}

/* ── Navigation ─────────────────────────────────────────────── */
function bindNav() {
  $$(".nav-tab").forEach(tab => {
    tab.addEventListener("click", () => switchPage(tab.dataset.page));
  });
}

function switchPage(name) {
  $$(".nav-tab").forEach(t => t.classList.toggle("active", t.dataset.page === name));
  $$(".page").forEach(p => p.classList.toggle("active", p.id === `page-${name}`));

  if (name === "portfolio")    loadPortfolio();
  if (name === "transactions") loadTransactions();
  if (name === "history")      loadHistory();
}

/* ── Market Page ────────────────────────────────────────────── */
async function loadMarket() {
  try {
    state.stocks = await apiGet("/stocks");
    renderMarket();
  } catch (_) { /* keep old data if poll fails */ }
}

function renderMarket() {
  const tbody = $("market-tbody");
  const prev  = {};
  $$("[data-price-cell]").forEach(el => { prev[el.dataset.priceCel] = el.textContent; });

  tbody.innerHTML = state.stocks.map(s => {
    const up   = s.dayChangePercent >= 0;
    const dir  = s.dayChangePercent === 0 ? "flat" : up ? "up" : "down";
    const arrow = dir === "flat" ? "→" : up ? "▲" : "▼";
    const svg  = sparklineSVG(s.history, up ? "#3fb950" : "#f85149");
    return `
    <tr onclick="openTradeModal('${s.symbol}')">
      <td><span class="sym">${s.symbol}</span><br><span class="co">${s.companyName}</span></td>
      <td class="price mono" data-price-cel="${s.symbol}">${fmt$(s.currentPrice)}</td>
      <td><span class="badge ${dir}">${arrow} ${Math.abs(s.dayChangeAmount).toFixed(2)}</span></td>
      <td><span class="badge ${dir}">${arrow} ${Math.abs(s.dayChangePercent).toFixed(2)}%</span></td>
      <td class="hide-mobile">${fmt$(s.openPrice)}</td>
      <td class="hide-mobile">${svg}</td>
      <td>
        <button class="btn btn-success btn-sm" onclick="event.stopPropagation(); openTradeModal('${s.symbol}','BUY')">Buy</button>
        <button class="btn btn-danger  btn-sm" onclick="event.stopPropagation(); openTradeModal('${s.symbol}','SELL')" style="margin-left:6px">Sell</button>
      </td>
    </tr>`;
  }).join("");

  // Flash cells that changed
  $$("[data-price-cel]").forEach(el => {
    const sym = el.dataset.priceCel;
    const oldVal = prev[sym];
    if (oldVal && oldVal !== el.textContent) {
      const stock = state.stocks.find(s => s.symbol === sym);
      const cls   = (stock && stock.currentPrice > stock.previousPrice) ? "flash-up" : "flash-down";
      el.classList.add(cls);
      setTimeout(() => el.classList.remove(cls), 600);
    }
  });
}

function sparklineSVG(history, color) {
  if (!history || history.length < 2) return "";
  const w = 90, h = 32, pad = 2;
  const min = Math.min(...history), max = Math.max(...history);
  const range = max - min || 1;
  const pts = history.map((v, i) => {
    const x = pad + (i / (history.length - 1)) * (w - pad * 2);
    const y = h - pad - ((v - min) / range) * (h - pad * 2);
    return `${x.toFixed(1)},${y.toFixed(1)}`;
  });
  return `<svg class="sparkline" viewBox="0 0 ${w} ${h}" width="${w}" height="${h}">
    <polyline points="${pts.join(" ")}" fill="none" stroke="${color}" stroke-width="1.5" stroke-linejoin="round"/>
  </svg>`;
}

/* ── Trade Modal ────────────────────────────────────────────── */
function bindTradeModal() {
  $("modal-overlay").addEventListener("click", e => {
    if (e.target === $("modal-overlay")) closeTradeModal();
  });
  $("modal-close").addEventListener("click", closeTradeModal);
  $("trade-qty").addEventListener("input", updateTradePreview);
  $$(".trade-type-btn").forEach(btn => {
    btn.addEventListener("click", () => {
      $$(".trade-type-btn").forEach(b => b.classList.remove("active"));
      btn.classList.add("active");
      state.tradeModal.type = btn.dataset.type;
      updateTradePreview();
    });
  });
  $("btn-confirm-trade").addEventListener("click", executeTrade);
}

function openTradeModal(symbol, type = "BUY") {
  const stock = state.stocks.find(s => s.symbol === symbol);
  if (!stock) return;
  state.tradeModal.symbol = symbol;
  state.tradeModal.type   = type;

  $("modal-stock-symbol").textContent = symbol;
  $("modal-stock-name").textContent   = stock.companyName;
  $("trade-qty").value = 1;
  $("trade-error").classList.add("hidden");

  $$(".trade-type-btn").forEach(b => {
    b.classList.toggle("active", b.dataset.type === type);
  });
  $("btn-confirm-trade").className = `btn btn-full ${type === "BUY" ? "btn-success" : "btn-danger"}`;
  $("btn-confirm-trade").textContent = type === "BUY" ? "✓  Buy Shares" : "✓  Sell Shares";

  updateTradePreview();
  $("modal-overlay").classList.remove("hidden");
  $("trade-qty").focus();
}

function closeTradeModal() {
  $("modal-overlay").classList.add("hidden");
}

function updateTradePreview() {
  const symbol = state.tradeModal.symbol;
  const stock  = state.stocks.find(s => s.symbol === symbol);
  if (!stock) return;
  const qty  = parseInt($("trade-qty").value) || 0;
  const type = state.tradeModal.type;
  const cost = qty * stock.currentPrice;

  $("trade-price").textContent = fmt$(stock.currentPrice);
  $("trade-total").textContent = fmt$(cost);
  $("trade-cash").textContent  = fmt$(state.cashBalance);

  $("btn-confirm-trade").disabled = qty <= 0;
}

async function executeTrade() {
  const { symbol, type } = state.tradeModal;
  const qty = parseInt($("trade-qty").value);
  if (qty <= 0) return;

  $("btn-confirm-trade").disabled = true;
  $("trade-error").classList.add("hidden");

  try {
    const endpoint = type === "BUY" ? "/buy" : "/sell";
    const data = await apiPost(endpoint, { symbol, quantity: qty }, true);
    const stock = state.stocks.find(s => s.symbol === symbol);

    closeTradeModal();
    // Refresh cash from portfolio
    const portfolio = await apiGet("/portfolio", true);
    state.cashBalance = portfolio.cashBalance;
    sessionStorage.setItem("stp_cash", state.cashBalance);
    updateCashDisplay();

    showToast("success",
      `${type} Order Executed`,
      `${qty} × ${symbol} @ ${fmt$(stock?.currentPrice ?? 0)} = ${fmt$(data.totalAmount)}`
    );
    // If portfolio page visible, refresh it
    if (document.querySelector(".page.active")?.id === "page-portfolio") loadPortfolio();
  } catch (e) {
    $("trade-error").textContent = e.message;
    $("trade-error").classList.remove("hidden");
    $("btn-confirm-trade").disabled = false;
  }
}

/* ── Portfolio Page ──────────────────────────────────────────── */
async function loadPortfolio() {
  try {
    const p = await apiGet("/portfolio", true);
    state.portfolio = p;
    state.cashBalance = p.cashBalance;
    updateCashDisplay();
    renderPortfolio(p);
  } catch (e) {
    showToast("error", "Portfolio Error", e.message);
  }
}

function renderPortfolio(p) {
  const totalPnl = p.totalUnrealizedPnl;
  const pnlColor = totalPnl >= 0 ? "green" : "red";
  const pnlArrow = totalPnl >= 0 ? "▲" : "▼";

  $("stat-total-value").textContent   = fmt$(p.totalAccountValue);
  $("stat-cash").textContent          = fmt$(p.cashBalance);
  $("stat-holdings-val").textContent  = fmt$(p.totalHoldingsValue);
  $("stat-pnl").textContent           = `${pnlArrow} ${fmt$(Math.abs(totalPnl))}`;
  $("stat-pnl").className             = `value ${pnlColor}`;
  $("stat-pnl-pct").textContent       = `${p.overallPnlPercent > 0 ? "+" : ""}${p.overallPnlPercent}% overall`;

  const tbody = $("holdings-tbody");
  if (!p.holdings || p.holdings.length === 0) {
    tbody.innerHTML = `<tr><td colspan="8">
      <div class="empty-state">
        <div class="icon">📭</div>
        <h4>No holdings yet</h4>
        <p>Head to the Market tab and buy your first shares!</p>
      </div></td></tr>`;
    return;
  }

  tbody.innerHTML = p.holdings.map(h => {
    const pnl   = h.unrealizedPnl;
    const dir   = pnl >= 0 ? "green" : "red";
    const arrow = pnl >= 0 ? "▲" : "▼";
    return `<tr>
      <td><strong style="color:var(--accent)">${h.symbol}</strong></td>
      <td class="hide-mobile muted small">${h.companyName}</td>
      <td class="mono">${h.quantity}</td>
      <td class="mono">${fmt$(h.avgBuyPrice)}</td>
      <td class="mono bold">${fmt$(h.currentPrice)}</td>
      <td class="mono">${fmt$(h.marketValue)}</td>
      <td class="mono" style="color:var(--${dir})">${arrow} ${fmt$(Math.abs(pnl))} <span class="muted small">(${h.unrealizedPnlPercent > 0 ? "+" : ""}${h.unrealizedPnlPercent}%)</span></td>
      <td>
        <button class="btn btn-success btn-sm" onclick="openTradeModal('${h.symbol}','BUY')">Buy</button>
        <button class="btn btn-danger  btn-sm" onclick="openTradeModal('${h.symbol}','SELL')" style="margin-left:6px">Sell</button>
      </td>
    </tr>`;
  }).join("");
}

/* ── Performance History ─────────────────────────────────────── */
async function loadHistory() {
  try {
    const history = await apiGet("/portfolio/history", true);
    renderPerfChart(history);
  } catch (e) {
    showToast("error", "History Error", e.message);
  }
}

function renderPerfChart(data) {
  const canvas = $("perf-chart");
  if (!canvas) return;

  if (!data || data.length < 2) {
    $("chart-empty").classList.remove("hidden");
    canvas.classList.add("hidden");
    return;
  }
  $("chart-empty").classList.add("hidden");
  canvas.classList.remove("hidden");

  const ctx   = canvas.getContext("2d");
  const W     = canvas.offsetWidth || canvas.width;
  const H     = canvas.height;
  const pad   = { top: 16, right: 16, bottom: 36, left: 72 };
  const iW    = W - pad.left - pad.right;
  const iH    = H - pad.top  - pad.bottom;

  const values    = data.map(d => d.totalValue);
  const minVal    = Math.min(...values);
  const maxVal    = Math.max(...values);
  const valueRange = maxVal - minVal || 1;
  const firstVal  = values[0];
  const lastVal   = values[values.length - 1];
  const gainColor = lastVal >= firstVal ? "#3fb950" : "#f85149";

  canvas.width  = W;
  ctx.clearRect(0, 0, W, H);

  // Grid lines
  ctx.strokeStyle = "#30363d"; ctx.lineWidth = 1;
  for (let i = 0; i <= 4; i++) {
    const y = pad.top + (i / 4) * iH;
    ctx.beginPath(); ctx.moveTo(pad.left, y); ctx.lineTo(pad.left + iW, y); ctx.stroke();
    const val = maxVal - (i / 4) * valueRange;
    ctx.fillStyle = "#8b949e"; ctx.font = "11px monospace"; ctx.textAlign = "right";
    ctx.fillText(fmtShort(val), pad.left - 6, y + 4);
  }

  const toX = i => pad.left + (i / (data.length - 1)) * iW;
  const toY = v => pad.top  + (1 - (v - minVal) / valueRange) * iH;

  // Gradient fill
  const grad = ctx.createLinearGradient(0, pad.top, 0, pad.top + iH);
  grad.addColorStop(0, gainColor + "55");
  grad.addColorStop(1, gainColor + "00");
  ctx.beginPath();
  ctx.moveTo(toX(0), toY(values[0]));
  data.forEach((_, i) => ctx.lineTo(toX(i), toY(values[i])));
  ctx.lineTo(toX(data.length - 1), pad.top + iH);
  ctx.lineTo(toX(0), pad.top + iH);
  ctx.closePath();
  ctx.fillStyle = grad; ctx.fill();

  // Line
  ctx.beginPath();
  ctx.strokeStyle = gainColor; ctx.lineWidth = 2.5;
  ctx.lineJoin = "round"; ctx.lineCap = "round";
  ctx.moveTo(toX(0), toY(values[0]));
  data.forEach((_, i) => ctx.lineTo(toX(i), toY(values[i])));
  ctx.stroke();

  // X-axis labels (sample ~5 evenly)
  const step = Math.max(1, Math.floor(data.length / 5));
  ctx.fillStyle = "#8b949e"; ctx.font = "10px monospace"; ctx.textAlign = "center";
  for (let i = 0; i < data.length; i += step) {
    const ts = data[i].timestamp.slice(5, 16); // MM-DD HH:mm
    ctx.fillText(ts, toX(i), H - 8);
  }
}

function fmtShort(v) {
  if (v >= 1_000_000) return "$" + (v / 1_000_000).toFixed(2) + "M";
  if (v >= 1_000)     return "$" + (v / 1_000).toFixed(1) + "K";
  return "$" + v.toFixed(0);
}

/* ── Transactions Page ───────────────────────────────────────── */
async function loadTransactions() {
  try {
    const txs = await apiGet("/transactions", true);
    renderTransactions(txs);
  } catch (e) {
    showToast("error", "Load failed", e.message);
  }
}

function renderTransactions(txs) {
  const tbody = $("tx-tbody");
  if (!txs || txs.length === 0) {
    tbody.innerHTML = `<tr><td colspan="7">
      <div class="empty-state">
        <div class="icon">📋</div>
        <h4>No transactions yet</h4>
        <p>Your trade history will appear here after you buy or sell stocks.</p>
      </div></td></tr>`;
    return;
  }
  tbody.innerHTML = [...txs].reverse().map(t => `<tr>
    <td class="mono small muted hide-mobile">${t.id.slice(0,8)}…</td>
    <td><span class="tx-type ${t.type}">${t.type}</span></td>
    <td><strong style="color:var(--accent)">${t.symbol}</strong></td>
    <td class="mono">${t.quantity}</td>
    <td class="mono">${fmt$(t.pricePerUnit)}</td>
    <td class="mono bold">${fmt$(t.totalAmount)}</td>
    <td class="muted small">${t.timestamp}</td>
  </tr>`).join("");
}

/* ── API Helpers ─────────────────────────────────────────────── */
async function apiGet(path, auth = false) {
  const headers = { "Content-Type": "application/json" };
  if (auth) headers["Authorization"] = "Bearer " + state.token;
  const res = await fetch(API + path, { headers });
  const data = await res.json();
  if (!res.ok) throw new Error(data.error || "Request failed");
  return data;
}

async function apiPost(path, body, auth = false) {
  const headers = { "Content-Type": "application/json" };
  if (auth) headers["Authorization"] = "Bearer " + state.token;
  const res = await fetch(API + path, {
    method: "POST",
    headers,
    body: JSON.stringify(body),
  });
  const data = await res.json();
  if (!res.ok) throw new Error(data.error || "Request failed");
  return data;
}

/* ── Toast ───────────────────────────────────────────────────── */
function showToast(type, title, msg, duration = 4000) {
  const icons = { success: "✅", error: "❌", info: "ℹ️" };
  const el = document.createElement("div");
  el.className = `toast ${type}`;
  el.innerHTML = `
    <div class="toast-icon">${icons[type] || "ℹ️"}</div>
    <div class="toast-body">
      <div class="toast-title">${title}</div>
      ${msg ? `<div class="toast-msg">${msg}</div>` : ""}
    </div>`;
  $("toast-container").appendChild(el);
  setTimeout(() => { el.style.opacity = "0"; el.style.transition = "opacity .4s"; }, duration - 400);
  setTimeout(() => el.remove(), duration);
}

/* ── Formatters ─────────────────────────────────────────────── */
function fmt$(n) {
  if (n == null || isNaN(n)) return "$0.00";
  return "$" + Number(n).toLocaleString("en-US", { minimumFractionDigits: 2, maximumFractionDigits: 2 });
}

/* ── Button Loading ──────────────────────────────────────────── */
function setLoading(btnId, loading) {
  const btn = $(btnId);
  btn.disabled = loading;
  btn.textContent = loading ? "Please wait…" : (btnId === "btn-login" ? "Sign In" : "Create Account");
}
