package com.orderflow.payment;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Locale;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import com.stripe.StripeClient;
import com.stripe.exception.ApiConnectionException;
import com.stripe.exception.AuthenticationException;
import com.stripe.exception.CardException;
import com.stripe.exception.InvalidRequestException;
import com.stripe.exception.StripeException;
import com.stripe.model.PaymentIntent;
import com.stripe.model.Refund;
import com.stripe.net.RequestOptions;
import com.stripe.param.PaymentIntentCreateParams;
import com.stripe.param.PaymentIntentSearchParams;
import com.stripe.param.RefundCreateParams;

/**
 * Stripe (test or live mode) through PaymentIntents, enabled with payment.provider=stripe.
 *
 * The browser turns the card into a PaymentMethod with Stripe Elements; this server only sees the
 * "pm_..." id, which keeps card data out of PCI scope. Each charge is a confirmed PaymentIntent
 * sent with the order-derived idempotency key, so a retry can never create a second charge, and
 * tagged with the order id so lookup() can find it later.
 *
 * Error mapping is what makes recovery safe: card and request errors are definite FAILED results;
 * network errors, rate limits and Stripe outages are UNKNOWN, leaving the order PENDING for the
 * webhook or the sweeper to settle.
 */
@Component
@ConditionalOnProperty(name = "payment.provider", havingValue = "stripe")
public class StripePaymentGateway implements PaymentGateway {

    private static final Logger log = LoggerFactory.getLogger(StripePaymentGateway.class);
    static final String ORDER_ID = "order_id";

    private final StripeClient stripe;

    public StripePaymentGateway(@Value("${payment.stripe.secret-key}") String secretKey,
            @Value("${payment.stripe.api-base:https://api.stripe.com}") String apiBase,
            @Value("${payment.stripe.max-network-retries:2}") int maxNetworkRetries) {
        if (secretKey == null || secretKey.isBlank()) {
            throw new IllegalStateException("payment.provider=stripe needs STRIPE_SECRET_KEY");
        }
        this.stripe = StripeClient.builder()
                .setApiKey(secretKey)
                .setApiBase(apiBase)
                .setConnectTimeout(5_000)
                .setReadTimeout(20_000)
                // Stripe's client reuses the idempotency key on its own retries
                .setMaxNetworkRetries(maxNetworkRetries)
                .build();
    }

    @Override
    public String name() {
        return "stripe";
    }

    @Override
    public PaymentResult charge(PaymentRequest request) {
        if (!(request.method() instanceof ProviderPaymentMethod token)) {
            // Raw card numbers must never be sent from our server; that is what Elements is for
            return PaymentResult.failed("raw_card_not_supported");
        }
        PaymentIntentCreateParams params = PaymentIntentCreateParams.builder()
                .setAmount(toMinorUnits(request.amount()))
                .setCurrency(request.currency().toLowerCase(Locale.ROOT))
                .setPaymentMethod(token.id())
                .setConfirm(true)
                // No redirect-based methods: the API answers synchronously
                .setAutomaticPaymentMethods(PaymentIntentCreateParams.AutomaticPaymentMethods.builder()
                        .setEnabled(true)
                        .setAllowRedirects(PaymentIntentCreateParams.AutomaticPaymentMethods.AllowRedirects.NEVER)
                        .build())
                .putMetadata(ORDER_ID, String.valueOf(request.orderId()))
                .build();
        RequestOptions options = RequestOptions.builder().setIdempotencyKey(request.idempotencyKey()).build();
        try {
            return toResult(stripe.v1().paymentIntents().create(params, options));
        } catch (CardException e) {
            return PaymentResult.failed(e.getDeclineCode() != null ? e.getDeclineCode() : e.getCode());
        } catch (InvalidRequestException e) {
            log.warn("Stripe rejected the charge for order {}: {}", request.orderId(), e.getMessage());
            return PaymentResult.failed(e.getCode() != null ? e.getCode() : "invalid_request");
        } catch (AuthenticationException e) { // includes PermissionException
            // A bad or restricted key: nothing was charged, and retrying won't help
            log.error("Stripe credentials rejected; check STRIPE_SECRET_KEY", e);
            return PaymentResult.failed("payment_provider_misconfigured");
        } catch (StripeException e) {
            return unknown("charge", request.orderId(), e);
        }
    }

    @Override
    public PaymentResult refund(String providerReference, BigDecimal amount, String idempotencyKey) {
        RefundCreateParams params = RefundCreateParams.builder()
                .setPaymentIntent(providerReference)
                .setAmount(toMinorUnits(amount))
                .build();
        try {
            Refund refund = stripe.v1().refunds().create(params,
                    RequestOptions.builder().setIdempotencyKey(idempotencyKey).build());
            return "failed".equals(refund.getStatus()) || "canceled".equals(refund.getStatus())
                    ? PaymentResult.failed("refund_" + refund.getStatus())
                    : PaymentResult.succeeded(refund.getId());
        } catch (StripeException e) {
            log.error("Stripe refund failed for {}", providerReference, e);
            return PaymentResult.failed(e.getCode() != null ? e.getCode() : "refund_error");
        }
    }

    @Override
    public PaymentResult lookup(Long orderId, String idempotencyKey) {
        PaymentIntentSearchParams params = PaymentIntentSearchParams.builder()
                .setQuery("metadata['" + ORDER_ID + "']:'" + orderId + "'")
                .build();
        try {
            List<PaymentIntent> intents = stripe.v1().paymentIntents().search(params).getData();
            for (PaymentIntent intent : intents) {
                if ("succeeded".equals(intent.getStatus())) {
                    return PaymentResult.succeeded(intent.getId());
                }
            }
            for (PaymentIntent intent : intents) {
                if ("processing".equals(intent.getStatus())) {
                    return PaymentResult.unknown("processing");
                }
            }
            return PaymentResult.failed(intents.isEmpty() ? "no_charge_found" : "not_paid");
        } catch (StripeException e) {
            return unknown("lookup", orderId, e);
        }
    }

    static PaymentResult toResult(PaymentIntent intent) {
        return switch (intent.getStatus()) {
            case "succeeded" -> PaymentResult.succeeded(intent.getId());
            case "processing" -> PaymentResult.unknown("processing");
            // 3-D Secure would need a browser round trip this flow doesn't offer; treat as a decline
            case "requires_action" -> PaymentResult.failed("authentication_required");
            default -> PaymentResult.failed(intent.getLastPaymentError() != null
                    && intent.getLastPaymentError().getCode() != null
                            ? intent.getLastPaymentError().getCode() : intent.getStatus());
        };
    }

    // USD and other two-decimal currencies; Stripe expects integer cents
    static long toMinorUnits(BigDecimal amount) {
        return amount.setScale(2, RoundingMode.UNNECESSARY).movePointRight(2).longValueExact();
    }

    private static PaymentResult unknown(String operation, Long orderId, StripeException e) {
        String reason = e instanceof ApiConnectionException ? "network_error" : "stripe_unavailable";
        log.error("Stripe {} for order {} did not complete ({}); outcome unknown", operation, orderId, reason, e);
        return PaymentResult.unknown(reason);
    }
}
