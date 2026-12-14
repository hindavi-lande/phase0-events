package com.example.events.common;

public class EventConflictException extends RuntimeException {

    public EventConflictException(String message) {
        super(message);
    }
}
