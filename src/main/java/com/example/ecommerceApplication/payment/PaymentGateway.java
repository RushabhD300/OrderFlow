package com.example.ecommerceApplication.payment;

import java.math.BigDecimal;

/**
 * Boundary to an external payment provider. Implementations must treat the idempotency key
 * the way Stripe does: a repeated key returns the original result instead of charging again.
 */
public interface PaymentGateway {

    String name();

    PaymentResult charge(PaymentRequest request);

    PaymentResult refund(String providerReference, BigDecimal amount, String idempotencyKey);
}
