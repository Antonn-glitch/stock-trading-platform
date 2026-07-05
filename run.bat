@echo off
REM ============================================================
REM  CodeAlpha Stock Trading Platform – Build & Run (Windows)
REM ============================================================
cd /d "%~dp0"
setlocal EnableDelayedExpansion

set "SRC_DIR=backend\src"
set "OUT_DIR=backend\out"
set "LIB_DIR=backend\lib"
set "MAIN_CLASS=com.codealpha.stocktrading.Main"

echo ==> Compiling Java sources...
if not exist "%OUT_DIR%" mkdir "%OUT_DIR%"

REM Build classpath (include any JDBC driver jar if present)
set "CP=%OUT_DIR%"
for %%F in ("%LIB_DIR%\*.jar") do set "CP=!CP!;%%~fF"

set "FILES="
for /r "%SRC_DIR%" %%F in (*.java) do set "FILES=!FILES! "%%~fF""

javac -cp "%CP%" -d "%OUT_DIR%" -source 11 -target 11 !FILES!

if errorlevel 1 (
    echo [ERROR] Compilation failed.
    pause
    exit /b 1
)

echo ==> Compilation successful.
echo ==> Starting server on http://localhost:8080
echo ==> Open frontend\index.html in your browser to trade.
echo.
java -cp "%CP%" %MAIN_CLASS%
pause
