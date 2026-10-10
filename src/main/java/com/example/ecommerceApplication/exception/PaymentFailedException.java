package com.example.ecommerceApplication.exception;

import org.springframework.http.HttpStatus;

/** The order was recorded but the charge was declined; stock has been released. */
public class PaymentFailedException extends BusinessException {

    private final Long orderId;

    public PaymentFailedException(Long orderId, String reason) {
        super(HttpStatus.PAYMENT_REQUIRED, "Payment failed: " + reason);
        this.orderId = orderId;
    }

    public Long getOrderId() {
        return orderId;
    }
}
