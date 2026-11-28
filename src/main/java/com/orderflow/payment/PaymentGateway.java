package com.orderflow.payment;

import java.math.BigDecimal;

/**
 * Boundary to an external payment provider. Implementations must treat the idempotency key
 * the way Stripe does: a repeated key returns the original result instead of charging again.
 */
public interface PaymentGateway {

    String name();

    PaymentResult charge(PaymentRequest request);

    PaymentResult refund(String providerReference, BigDecimal amount, String idempotencyKey);

    /**
     * Asks the provider what happened to an earlier charge for this order, for when the original
     * call never returned an answer. FAILED here means the provider has no successful charge for
     * the order (including never having received one); UNKNOWN means ask again later.
     */
    PaymentResult lookup(Long orderId, String idempotencyKey);
}
