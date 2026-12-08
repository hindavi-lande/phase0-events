package com.example.events.common;

/**
 * Raised when query parameters are individually well-formed but collectively invalid, for
 * example when a lower time bound is after an upper time bound.
 */
public class InvalidQueryParameterException extends RuntimeException {

    public InvalidQueryParameterException(String message) {
        super(message);
    }
}
