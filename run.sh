#!/usr/bin/env bash
# ============================================================
#  CodeAlpha Stock Trading Platform – Build & Run (Linux/Mac)
# ============================================================
set -e
cd "$(dirname "$0")"

SRC_DIR="backend/src"
OUT_DIR="backend/out"
LIB_DIR="backend/lib"
MAIN_CLASS="com.codealpha.stocktrading.Main"

echo "==> Compiling Java sources..."
mkdir -p "$OUT_DIR"

# Build classpath from any jars in lib/ (e.g. PostgreSQL JDBC driver)
CP="$OUT_DIR"
for jar in "$LIB_DIR"/*.jar 2>/dev/null; do
    [ -f "$jar" ] && CP="$CP:$jar"
done

find "$SRC_DIR" -name "*.java" > /tmp/sources.txt
javac -cp "$CP" -d "$OUT_DIR" -source 11 -target 11 @/tmp/sources.txt

echo "==> Compilation successful."
echo "==> Starting server (API on http://localhost:8080)..."
echo "==> Open frontend/index.html in your browser to use the trading platform."
echo ""
java -cp "$CP" "$MAIN_CLASS"
