package com.example.ecommerceApplication.exception;

import org.springframework.http.HttpStatus;

/** Base for expected, user-facing failures; the status drives the API response code. */
public abstract class BusinessException extends RuntimeException {

    private final HttpStatus status;

    protected BusinessException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    public HttpStatus getStatus() {
        return status;
    }
}
