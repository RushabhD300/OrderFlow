package com.orderflow.payment;

/** A payment method created by the provider's client-side SDK (e.g. Stripe's "pm_..." id). */
public record ProviderPaymentMethod(String id) implements PaymentMethod {

    @Override
    public String last4() {
        return null;
    }
}
