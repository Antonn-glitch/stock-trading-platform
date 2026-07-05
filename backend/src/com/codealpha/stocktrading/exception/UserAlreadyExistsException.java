package com.codealpha.stocktrading.exception;

/** Thrown on registration when the chosen username is already taken. */
public class UserAlreadyExistsException extends RuntimeException {
    public UserAlreadyExistsException(String message) {
        super(message);
    }
}
