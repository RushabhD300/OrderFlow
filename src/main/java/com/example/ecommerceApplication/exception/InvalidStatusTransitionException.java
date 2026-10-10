package com.example.ecommerceApplication.exception;

import org.springframework.http.HttpStatus;

public class InvalidStatusTransitionException extends BusinessException {

    public InvalidStatusTransitionException(String message) {
        super(HttpStatus.CONFLICT, message);
    }
}
