package com.orderflow.payment;

/**
 * How the customer pays: raw card details (only the in-process mock gateway accepts these) or a
 * token the provider issued in the browser, e.g. a Stripe PaymentMethod id from Stripe Elements,
 * so card numbers never reach this server.
 */
public sealed interface PaymentMethod permits CardDetails, ProviderPaymentMethod {

    /** Last four card digits when known up front; null for provider tokens. */
    String last4();
}
