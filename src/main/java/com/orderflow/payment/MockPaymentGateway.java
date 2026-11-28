package com.orderflow.payment;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * In-process stand-in for a real provider, using Stripe's test card numbers:
 * 4242 4242 4242 4242 succeeds, 4000 0000 0000 0002 is declined,
 * 4000 0000 0000 9995 fails with insufficient funds. Any other Luhn-valid number succeeds.
 * Stripe's test PaymentMethod ids work too (pm_card_visa, pm_card_chargeDeclined,
 * pm_card_chargeDeclinedInsufficientFunds), so the token flow can be exercised without Stripe.
 */
@Component
@ConditionalOnProperty(name = "payment.provider", havingValue = "mock", matchIfMissing = true)
public class MockPaymentGateway implements PaymentGateway {

    static final String DECLINED_CARD = "4000000000000002";
    static final String INSUFFICIENT_FUNDS_CARD = "4000000000009995";

    private final Map<String, PaymentResult> resultsByKey = new ConcurrentHashMap<>();

    @Override
    public String name() {
        return "mock";
    }

    @Override
    public PaymentResult charge(PaymentRequest request) {
        return resultsByKey.computeIfAbsent("charge:" + request.idempotencyKey(), k -> switch (request.method()) {
            case CardDetails card -> evaluate(card);
            case ProviderPaymentMethod token -> evaluate(token);
        });
    }

    @Override
    public PaymentResult refund(String providerReference, BigDecimal amount, String idempotencyKey) {
        return resultsByKey.computeIfAbsent("refund:" + idempotencyKey,
                k -> PaymentResult.succeeded("mock_re_" + UUID.randomUUID()));
    }

    @Override
    public PaymentResult lookup(Long orderId, String idempotencyKey) {
        PaymentResult earlier = resultsByKey.get("charge:" + idempotencyKey);
        return earlier != null ? earlier : PaymentResult.failed("no_charge_found");
    }

    private static PaymentResult evaluate(ProviderPaymentMethod token) {
        return switch (token.id()) {
            case "pm_card_chargeDeclined" -> PaymentResult.failed("card_declined");
            case "pm_card_chargeDeclinedInsufficientFunds" -> PaymentResult.failed("insufficient_funds");
            default -> PaymentResult.succeeded("mock_ch_" + UUID.randomUUID());
        };
    }

    private PaymentResult evaluate(CardDetails card) {
        if (!passesLuhn(card.number())) {
            return PaymentResult.failed("invalid_card_number");
        }
        if (YearMonth.of(card.expYear(), card.expMonth()).isBefore(YearMonth.now())) {
            return PaymentResult.failed("expired_card");
        }
        return switch (card.number()) {
            case DECLINED_CARD -> PaymentResult.failed("card_declined");
            case INSUFFICIENT_FUNDS_CARD -> PaymentResult.failed("insufficient_funds");
            default -> PaymentResult.succeeded("mock_ch_" + UUID.randomUUID());
        };
    }

    static boolean passesLuhn(String number) {
        if (!number.matches("\\d{12,19}")) {
            return false;
        }
        int sum = 0;
        boolean doubleIt = false;
        for (int i = number.length() - 1; i >= 0; i--) {
            int d = number.charAt(i) - '0';
            if (doubleIt) {
                d *= 2;
                if (d > 9) {
                    d -= 9;
                }
            }
            sum += d;
            doubleIt = !doubleIt;
        }
        return sum % 10 == 0;
    }
}
