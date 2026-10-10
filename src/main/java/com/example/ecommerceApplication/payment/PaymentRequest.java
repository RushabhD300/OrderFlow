package com.example.ecommerceApplication.payment;

import java.math.BigDecimal;

public record PaymentRequest(Long orderId, BigDecimal amount, String currency, CardDetails card,
        String idempotencyKey) {
}
