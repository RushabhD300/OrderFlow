package com.orderflow.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.util.HexFormat;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.jayway.jsonpath.JsonPath;
import com.orderflow.model.PaymentStatus;
import com.orderflow.model.Product;
import com.orderflow.model.User;
import com.orderflow.repository.OrderRepository;
import com.orderflow.service.CartService;
import com.orderflow.support.IntegrationTest;
import com.orderflow.support.TestFixtures;
import com.stripe.Stripe;

/**
 * Stripe mode end to end, offline: Stripe is unreachable during checkout (the order stays PENDING
 * with a 202), then a signed webhook settles it. The API base points at a closed port.
 */
@IntegrationTest
@TestPropertySource(properties = {
        "payment.provider=stripe",
        "payment.stripe.secret-key=sk_test_dummy",
        "payment.stripe.publishable-key=pk_test_dummy",
        "payment.stripe.webhook-secret=" + StripeWebhookTest.SECRET,
        "payment.stripe.api-base=http://127.0.0.1:9",
        "payment.stripe.max-network-retries=0" })
class StripeWebhookTest {

    static final String SECRET = "whsec_test_secret";

    @Autowired
    MockMvc mvc;
    @Autowired
    TestFixtures fixtures;
    @Autowired
    CartService cartService;
    @Autowired
    OrderRepository orderRepository;

    private User alice;
    private Product laptop;

    @BeforeEach
    void setUp() {
        fixtures.reset();
        User admin = fixtures.admin();
        alice = fixtures.customer("alice");
        laptop = fixtures.product(admin, "Laptop", 5, "10.00");
        cartService.addItem(alice.getId(), laptop.getId(), 2);
    }

    private long checkoutWhileStripeIsDown() throws Exception {
        String body = mvc.perform(post("/api/v1/checkout").with(user(TestFixtures.principal(alice))).with(csrf())
                        .header("Idempotency-Key", "k1").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"paymentMethodId\":\"pm_card_visa\"}"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.paymentStatus").value("PENDING"))
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.id")).longValue();
    }

    private static String event(String type, long orderId, String extra) {
        return """
                {"id":"evt_1","object":"event","api_version":"%s","type":"%s","data":{"object":
                  {"id":"pi_1","object":"payment_intent","status":"x","metadata":{"order_id":"%d"}%s}}}"""
                .formatted(Stripe.API_VERSION, type, orderId, extra);
    }

    private static String sign(String payload, String secret) throws Exception {
        long timestamp = System.currentTimeMillis() / 1000;
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        String signature = HexFormat.of().formatHex(mac.doFinal((timestamp + "." + payload).getBytes(StandardCharsets.UTF_8)));
        return "t=" + timestamp + ",v1=" + signature;
    }

    private ResultActions deliver(String payload, String signature) throws Exception {
        // No session and no CSRF token: Stripe has neither
        return mvc.perform(post(StripeWebhookController.PATH).contentType(MediaType.APPLICATION_JSON)
                .header("Stripe-Signature", signature).content(payload));
    }

    private PaymentStatus statusOf(long orderId) {
        return orderRepository.findById(orderId).orElseThrow().getPaymentStatus();
    }

    @Test
    void aSignedSucceededEventSettlesThePendingOrder() throws Exception {
        long orderId = checkoutWhileStripeIsDown();
        assertThat(fixtures.stockOf(laptop)).isEqualTo(3);

        String payload = event("payment_intent.succeeded", orderId, "");
        deliver(payload, sign(payload, SECRET)).andExpect(status().isOk());
        assertThat(statusOf(orderId)).isEqualTo(PaymentStatus.PAID);

        // Stripe redelivers events; the second one changes nothing
        deliver(payload, sign(payload, SECRET)).andExpect(status().isOk());
        assertThat(statusOf(orderId)).isEqualTo(PaymentStatus.PAID);
        assertThat(fixtures.stockOf(laptop)).isEqualTo(3);
    }

    @Test
    void aFailedEventReleasesTheStock() throws Exception {
        long orderId = checkoutWhileStripeIsDown();

        String payload = event("payment_intent.payment_failed", orderId,
                ",\"last_payment_error\":{\"code\":\"card_declined\"}");
        deliver(payload, sign(payload, SECRET)).andExpect(status().isOk());

        assertThat(statusOf(orderId)).isEqualTo(PaymentStatus.FAILED);
        assertThat(fixtures.stockOf(laptop)).isEqualTo(5);
    }

    @Test
    void forgedOrUnsignedEventsAreRejected() throws Exception {
        long orderId = checkoutWhileStripeIsDown();
        String payload = event("payment_intent.succeeded", orderId, "");

        deliver(payload, sign(payload, "whsec_attacker")).andExpect(status().isBadRequest());
        mvc.perform(post(StripeWebhookController.PATH).contentType(MediaType.APPLICATION_JSON).content(payload))
                .andExpect(status().isBadRequest());

        assertThat(statusOf(orderId)).isEqualTo(PaymentStatus.PENDING);
    }

    @Test
    void eventsForOtherOrdersOrTypesAreAcknowledgedAndIgnored() throws Exception {
        String unknownOrder = event("payment_intent.succeeded", 999_999, "");
        deliver(unknownOrder, sign(unknownOrder, SECRET)).andExpect(status().isOk());

        String otherType = event("charge.refunded", 1, "");
        deliver(otherType, sign(otherType, SECRET)).andExpect(status().isOk());
    }

    @Test
    void theReactAppIsToldToUseStripeElements() throws Exception {
        mvc.perform(get("/api/v1/payments/config"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.provider").value("stripe"))
                .andExpect(jsonPath("$.publishableKey").value("pk_test_dummy"));
    }
}
