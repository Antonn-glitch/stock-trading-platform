package com.codealpha.stocktrading.service;

import com.codealpha.stocktrading.dao.DataStore;
import com.codealpha.stocktrading.exception.AuthenticationException;
import com.codealpha.stocktrading.exception.InvalidRequestException;
import com.codealpha.stocktrading.exception.UserAlreadyExistsException;
import com.codealpha.stocktrading.model.User;
import com.codealpha.stocktrading.util.PasswordUtil;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Handles everything related to a user's identity: registering a new
 * account, authenticating, and issuing/validating session tokens.
 *
 * Session tokens are a simple in-memory map (token -> username). They are
 * intentionally lightweight for this educational project - they reset if
 * the server restarts, which just means users have to log in again.
 */
public class UserService {

    public static final double STARTING_CASH_BALANCE = 100_000.00;

    private final DataStore dataStore;
    private final ConcurrentHashMap<String, String> sessionTokens = new ConcurrentHashMap<>();

    public UserService(DataStore dataStore) {
        this.dataStore = dataStore;
    }

    public User register(String username, String password, String fullName) {
        if (username == null || username.trim().length() < 3) {
            throw new InvalidRequestException("Username must be at least 3 characters long");
        }
        if (password == null || password.length() < 4) {
            throw new InvalidRequestException("Password must be at least 4 characters long");
        }
        if (dataStore.userExists(username)) {
            throw new UserAlreadyExistsException("Username '" + username + "' is already taken");
        }
        String salt = PasswordUtil.generateSalt();
        String hash = PasswordUtil.hash(password, salt);
        User user = new User(username, fullName == null || fullName.isBlank() ? username : fullName,
                hash, salt, STARTING_CASH_BALANCE);
        dataStore.saveUser(user);
        return user;
    }

    /** Verifies credentials and returns a fresh session token. */
    public String login(String username, String password) {
        User user = dataStore.findUserByUsername(username);
        if (user == null || !PasswordUtil.matches(password, user.getSalt(), user.getPasswordHash())) {
            throw new AuthenticationException("Invalid username or password");
        }
        String token = UUID.randomUUID().toString();
        sessionTokens.put(token, username);
        return token;
    }

    public void logout(String token) {
        sessionTokens.remove(token);
    }

    /** Resolves a bearer token to the username it belongs to, or throws if invalid/missing. */
    public String resolveToken(String token) {
        if (token == null) throw new AuthenticationException("Missing authentication token");
        String username = sessionTokens.get(token);
        if (username == null) throw new AuthenticationException("Session expired or invalid - please log in again");
        return username;
    }

    public User getUser(String username) {
        User u = dataStore.findUserByUsername(username);
        if (u == null) throw new AuthenticationException("Unknown user: " + username);
        return u;
    }

    /** All registered usernames - used by PortfolioService's background snapshot task. */
    public List<String> getAllUsernames() {
        return dataStore.getAllUsernames();
    }
}
