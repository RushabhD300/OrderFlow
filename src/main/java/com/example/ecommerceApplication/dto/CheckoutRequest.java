package com.example.ecommerceApplication.dto;

import com.example.ecommerceApplication.payment.CardDetails;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

public record CheckoutRequest(
        @NotBlank @Pattern(regexp = "[0-9 -]{12,23}", message = "must be a card number") String cardNumber,
        @NotNull @Min(1) @Max(12) Integer expMonth,
        @NotNull @Min(2000) @Max(2100) Integer expYear,
        @NotBlank @Pattern(regexp = "[0-9]{3,4}", message = "must be 3 or 4 digits") String cvc) {

    public CardDetails toCard() {
        return new CardDetails(cardNumber.replaceAll("[ -]", ""), expMonth, expYear, cvc);
    }

    // Never let card data reach logs
    @Override
    public String toString() {
        return "CheckoutRequest[card=****]";
    }
}
