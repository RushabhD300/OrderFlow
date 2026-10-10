package com.example.ecommerceApplication.payment;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;

class MockPaymentGatewayTest {

    private final MockPaymentGateway gateway = new MockPaymentGateway();

    private static PaymentRequest request(String number, String key) {
        return new PaymentRequest(1L, new BigDecimal("10.00"), "USD", new CardDetails(number, 12, 2099, "123"), key);
    }

    @Test
    void approvesStandardTestCard() {
        PaymentResult result = gateway.charge(request("4242424242424242", "k1"));
        assertThat(result.success()).isTrue();
        assertThat(result.providerReference()).startsWith("mock_ch_");
    }

    @Test
    void declinesStripeDeclineCards() {
        assertThat(gateway.charge(request("4000000000000002", "k1")).failureReason()).isEqualTo("card_declined");
        assertThat(gateway.charge(request("4000000000009995", "k2")).failureReason()).isEqualTo("insufficient_funds");
    }

    @Test
    void rejectsNumbersFailingLuhnAndExpiredCards() {
        assertThat(gateway.charge(request("4242424242424241", "k1")).failureReason()).isEqualTo("invalid_card_number");
        PaymentRequest expired = new PaymentRequest(1L, BigDecimal.TEN, "USD",
                new CardDetails("4242424242424242", 1, 2020, "123"), "k2");
        assertThat(gateway.charge(expired).failureReason()).isEqualTo("expired_card");
    }

    @Test
    void sameIdempotencyKeyReturnsOriginalChargeInsteadOfChargingAgain() {
        PaymentResult first = gateway.charge(request("4242424242424242", "same"));
        PaymentResult retry = gateway.charge(request("4242424242424242", "same"));
        assertThat(retry).isEqualTo(first);
    }

    @Test
    void cardDetailsNeverPrintTheFullNumber() {
        assertThat(new CardDetails("4242424242424242", 12, 2099, "123").toString())
                .doesNotContain("424242424242").contains("4242");
    }
}
