package com.example.ecommerceApplication.payment;

/** Raw card input. Lives only for the duration of a charge and is never persisted or logged. */
public record CardDetails(String number, int expMonth, int expYear, String cvc) {

    public String last4() {
        return number.length() >= 4 ? number.substring(number.length() - 4) : number;
    }

    @Override
    public String toString() {
        return "CardDetails[****" + last4() + "]";
    }
}
