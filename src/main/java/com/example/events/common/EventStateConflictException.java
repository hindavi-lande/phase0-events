package com.example.events.common;

public class EventStateConflictException extends RuntimeException {

    public EventStateConflictException(String message) {
        super(message);
    }
}
