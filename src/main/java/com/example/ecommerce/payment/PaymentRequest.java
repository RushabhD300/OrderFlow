package com.example.ecommerce.payment;

import java.math.BigDecimal;

public record PaymentRequest(Long orderId, BigDecimal amount, String currency, CardDetails card,
        String idempotencyKey) {
}
