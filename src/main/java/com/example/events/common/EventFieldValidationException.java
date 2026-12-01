package com.example.events.common;

import java.util.Map;

public class EventFieldValidationException extends RuntimeException {

    private final Map<String, String> fieldErrors;

    public EventFieldValidationException(Map<String, String> fieldErrors) {
        super("Validation failed");
        this.fieldErrors = fieldErrors;
    }

    public Map<String, String> getFieldErrors() {
        return fieldErrors;
    }
}
