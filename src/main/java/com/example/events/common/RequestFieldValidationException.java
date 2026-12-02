package com.example.events.common;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

public class RequestFieldValidationException extends RuntimeException {

    private final Map<String, String> fieldErrors;

    public RequestFieldValidationException(Map<String, String> fieldErrors) {
        super("Validation failed");
        this.fieldErrors = Collections.unmodifiableMap(new LinkedHashMap<>(fieldErrors));
    }

    public Map<String, String> getFieldErrors() {
        return fieldErrors;
    }
}
