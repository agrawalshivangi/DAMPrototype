package com.example.dam.asset;

import java.util.List;

public class ValidationFailedException extends RuntimeException {
    private final List<String> details;
    public ValidationFailedException(List<String> details) {
        super("VALIDATION_FAILED");
        this.details = details;
    }
    public List<String> getDetails() { return details; }
}
