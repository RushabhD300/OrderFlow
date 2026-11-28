package com.orderflow.api;

import java.util.NoSuchElementException;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

import com.orderflow.payment.PaymentResult;
import com.orderflow.service.CheckoutService;
import com.stripe.exception.EventDataObjectDeserializationException;
import com.stripe.exception.SignatureVerificationException;
import com.stripe.model.Event;
import com.stripe.model.PaymentIntent;
import com.stripe.model.StripeObject;
import com.stripe.net.Webhook;

/**
 * Stripe calls this when a PaymentIntent settles. It is the fast path for orders whose checkout
 * request lost its answer (they stay PENDING); the reservation sweeper is the slow path.
 *
 * The signature check (Stripe-Signature: HMAC-SHA256 with the endpoint secret, 5-minute tolerance)
 * is the authentication, so the endpoint is public and CSRF-exempt. Settling is idempotent and
 * row-locked, so Stripe's redeliveries and races with the checkout thread are harmless.
 */
@RestController
@ConditionalOnProperty(name = "payment.provider", havingValue = "stripe")
public class StripeWebhookController {

    public static final String PATH = "/api/v1/payments/stripe/webhook";

    private static final String SUCCEEDED = "payment_intent.succeeded";
    private static final String FAILED = "payment_intent.payment_failed";
    private static final Logger log = LoggerFactory.getLogger(StripeWebhookController.class);

    private final CheckoutService checkoutService;
    private final String endpointSecret;

    public StripeWebhookController(CheckoutService checkoutService,
            @Value("${payment.stripe.webhook-secret}") String endpointSecret) {
        this.checkoutService = checkoutService;
        this.endpointSecret = endpointSecret;
    }

    @PostMapping(PATH)
    public ResponseEntity<Void> handle(@RequestBody String payload,
            @RequestHeader(name = "Stripe-Signature", required = false) String signature) {
        Event event;
        try {
            event = Webhook.constructEvent(payload, signature, endpointSecret);
        } catch (SignatureVerificationException | RuntimeException e) {
            log.warn("Rejected a Stripe webhook with a missing or invalid signature");
            return ResponseEntity.badRequest().build();
        }

        String type = event.getType();
        if (!SUCCEEDED.equals(type) && !FAILED.equals(type)) {
            return ResponseEntity.ok().build(); // subscribed to more than we act on
        }
        PaymentIntent intent = paymentIntent(event);
        String orderId = intent.getMetadata() == null ? null : intent.getMetadata().get("order_id");
        if (orderId == null) {
            return ResponseEntity.ok().build(); // not created by our checkout
        }

        PaymentResult result = SUCCEEDED.equals(type)
                ? PaymentResult.succeeded(intent.getId())
                : PaymentResult.failed(Optional.ofNullable(intent.getLastPaymentError())
                        .map(error -> error.getCode()).orElse("payment_failed"));
        try {
            checkoutService.settle(Long.valueOf(orderId), result);
            log.info("Stripe {} for order {} processed", type, orderId);
        } catch (NoSuchElementException | NumberFormatException e) {
            // Acknowledge anyway: redelivering an event for an order we don't have won't help
            log.warn("Stripe event {} references unknown order {}", event.getId(), orderId);
        }
        return ResponseEntity.ok().build();
    }

    // Events sent with a different API version than the SDK's are not deserialized by default
    private static PaymentIntent paymentIntent(Event event) {
        Optional<StripeObject> object = event.getDataObjectDeserializer().getObject();
        if (object.isPresent()) {
            return (PaymentIntent) object.get();
        }
        try {
            return (PaymentIntent) event.getDataObjectDeserializer().deserializeUnsafe();
        } catch (EventDataObjectDeserializationException e) {
            throw new IllegalStateException("Unreadable Stripe event " + event.getId(), e);
        }
    }
}
