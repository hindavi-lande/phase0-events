package com.example.events.common;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

public class EventValidationException extends RuntimeException {

    private final Map<String, String> fieldErrors;

    public EventValidationException(Map<String, String> fieldErrors) {
        super("Validation failed");
        this.fieldErrors = Collections.unmodifiableMap(new LinkedHashMap<>(fieldErrors));
    }

    public EventValidationException(String field, String message) {
        this(Map.of(field, message));
    }

    public Map<String, String> getFieldErrors() {
        return fieldErrors;
    }
}
