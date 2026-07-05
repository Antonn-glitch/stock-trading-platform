package com.codealpha.stocktrading.exception;

/** Thrown when an incoming API request is malformed (missing fields, bad quantity, etc.). */
public class InvalidRequestException extends RuntimeException {
    public InvalidRequestException(String message) {
        super(message);
    }
}
