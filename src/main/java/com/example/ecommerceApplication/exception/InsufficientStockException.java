package com.example.ecommerceApplication.exception;

import org.springframework.http.HttpStatus;

public class InsufficientStockException extends BusinessException {

    public InsufficientStockException(String message) {
        super(HttpStatus.CONFLICT, message);
    }
}
