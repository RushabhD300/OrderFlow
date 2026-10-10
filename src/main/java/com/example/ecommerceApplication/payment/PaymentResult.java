package com.example.ecommerceApplication.payment;

public record PaymentResult(boolean success, String providerReference, String failureReason) {

    public static PaymentResult succeeded(String providerReference) {
        return new PaymentResult(true, providerReference, null);
    }

    public static PaymentResult failed(String failureReason) {
        return new PaymentResult(false, null, failureReason);
    }
}
