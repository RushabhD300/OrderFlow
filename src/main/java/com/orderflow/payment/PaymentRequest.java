package com.orderflow.payment;

import java.math.BigDecimal;

public record PaymentRequest(Long orderId, BigDecimal amount, String currency, PaymentMethod method,
        String idempotencyKey) {
}
