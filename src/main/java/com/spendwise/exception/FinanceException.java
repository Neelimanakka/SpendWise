package com.spendwise.exception;

import org.springframework.http.HttpStatus;

public class FinanceException extends RuntimeException {
    private final HttpStatus status;

    public FinanceException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    public HttpStatus getStatus() { return status; }
}
