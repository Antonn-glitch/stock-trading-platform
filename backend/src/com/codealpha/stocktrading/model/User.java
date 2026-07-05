package com.codealpha.stocktrading.model;

/**
 * Represents a registered user/trader.
 *
 * The password is never stored in plain text - {@code passwordHash} holds a
 * salted SHA-256 digest produced by {@code PasswordUtil}. Cash balance is
 * mutated only through {@link #debit(double)} and {@link #credit(double)} so
 * that every change to a user's funds goes through one guarded code path.
 */
public class User {

    private final String username;
    private String fullName;
    private String passwordHash;
    private String salt;
    private double cashBalance;

    public User(String username, String fullName, String passwordHash, String salt, double cashBalance) {
        this.username = username;
        this.fullName = fullName;
        this.passwordHash = passwordHash;
        this.salt = salt;
        this.cashBalance = cashBalance;
    }

    public synchronized void debit(double amount) {
        if (amount < 0) throw new IllegalArgumentException("Debit amount cannot be negative");
        if (amount > cashBalance + 0.0001) {
            throw new IllegalStateException("Insufficient cash balance");
        }
        cashBalance = round2(cashBalance - amount);
    }

    public synchronized void credit(double amount) {
        if (amount < 0) throw new IllegalArgumentException("Credit amount cannot be negative");
        cashBalance = round2(cashBalance + amount);
    }

    private static double round2(double v) {
        return Math.round(v * 100.0) / 100.0;
    }

    public String getUsername() {
        return username;
    }

    public String getFullName() {
        return fullName;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public String getSalt() {
        return salt;
    }

    public synchronized double getCashBalance() {
        return cashBalance;
    }
}
