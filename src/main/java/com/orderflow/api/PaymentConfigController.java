package com.orderflow.api;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Tells the React app how to collect payment: Stripe Elements (with the publishable key) or the demo card form. */
@RestController
public class PaymentConfigController {

    public record PaymentConfig(String provider, String publishableKey) {
    }

    private final PaymentConfig config;

    public PaymentConfigController(@Value("${payment.provider:mock}") String provider,
            @Value("${payment.stripe.publishable-key:}") String publishableKey) {
        // The publishable key is designed to be public; the secret key never leaves the server
        this.config = new PaymentConfig(provider, "stripe".equals(provider) ? publishableKey : null);
    }

    @GetMapping("/api/v1/payments/config")
    public PaymentConfig config() {
        return config;
    }
}
