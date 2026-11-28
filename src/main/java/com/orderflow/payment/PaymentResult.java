package com.orderflow.payment;

/**
 * What the provider said about a charge. UNKNOWN means we never got an answer (timeout, network
 * error, provider outage): the money may or may not have moved, so the order must stay PENDING
 * until the provider is asked again, not be treated as a decline.
 */
public record PaymentResult(Outcome outcome, String providerReference, String failureReason) {

    public enum Outcome {
        SUCCEEDED, FAILED, UNKNOWN
    }

    public static PaymentResult succeeded(String providerReference) {
        return new PaymentResult(Outcome.SUCCEEDED, providerReference, null);
    }

    public static PaymentResult failed(String failureReason) {
        return new PaymentResult(Outcome.FAILED, null, failureReason);
    }

    public static PaymentResult unknown(String reason) {
        return new PaymentResult(Outcome.UNKNOWN, null, reason);
    }

    public boolean success() {
        return outcome == Outcome.SUCCEEDED;
    }

    public boolean isUnknown() {
        return outcome == Outcome.UNKNOWN;
    }
}
