package com.orderflow.dto.request;

import com.orderflow.payment.CardDetails;
import com.orderflow.payment.PaymentMethod;
import com.orderflow.payment.ProviderPaymentMethod;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;

/**
 * Either a provider token (paymentMethodId, e.g. from Stripe Elements: card data never reaches
 * this server) or raw card fields, which only the demo's mock gateway accepts.
 */
public record CheckoutRequest(
        @Pattern(regexp = "[0-9 -]{12,23}", message = "must be a card number") String cardNumber,
        @Min(1) @Max(12) Integer expMonth,
        @Min(2000) @Max(2100) Integer expYear,
        @Pattern(regexp = "[0-9]{3,4}", message = "must be 3 or 4 digits") String cvc,
        @Pattern(regexp = "pm_[A-Za-z0-9_]{1,250}", message = "must be a payment method id") String paymentMethodId) {

    @AssertTrue(message = "provide either a paymentMethodId or the card number, expiry month, expiry year and CVC")
    public boolean isPaymentDetailsComplete() {
        boolean anyCardField = cardNumber != null || expMonth != null || expYear != null || cvc != null;
        if (paymentMethodId != null) {
            return !anyCardField;
        }
        return cardNumber != null && !cardNumber.isBlank() && expMonth != null && expYear != null
                && cvc != null && !cvc.isBlank();
    }

    public PaymentMethod toPaymentMethod() {
        if (paymentMethodId != null) {
            return new ProviderPaymentMethod(paymentMethodId);
        }
        return new CardDetails(cardNumber.replaceAll("[ -]", ""), expMonth, expYear, cvc);
    }

    // Never let card data reach logs
    @Override
    public String toString() {
        return paymentMethodId != null ? "CheckoutRequest[paymentMethod=" + paymentMethodId + "]" : "CheckoutRequest[card=****]";
    }
}
