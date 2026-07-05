package com.codealpha.stocktrading.exception;

/** Thrown when login credentials are invalid or a session token is missing/expired. */
public class AuthenticationException extends RuntimeException {
    public AuthenticationException(String message) {
        super(message);
    }
}
