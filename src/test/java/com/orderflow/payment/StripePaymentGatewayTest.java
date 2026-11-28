package com.orderflow.payment;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

/** Runs the real Stripe SDK against a local stub of the Stripe API, so requests and error mapping are exact. */
class StripePaymentGatewayTest {

    private record Call(String method, String path, String body, String idempotencyKey) {
    }

    private HttpServer stripe;
    private final List<Call> calls = new CopyOnWriteArrayList<>();
    private volatile int status = 200;
    private volatile String response = "{}";
    private StripePaymentGateway gateway;

    @BeforeEach
    void startStub() throws IOException {
        stripe = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        stripe.createContext("/", this::respond);
        stripe.start();
        gateway = new StripePaymentGateway("sk_test_123", "http://127.0.0.1:" + stripe.getAddress().getPort(), 0);
    }

    @AfterEach
    void stopStub() {
        stripe.stop(0);
    }

    private void respond(HttpExchange exchange) throws IOException {
        String body = URLDecoder.decode(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8),
                StandardCharsets.UTF_8);
        calls.add(new Call(exchange.getRequestMethod(),
                URLDecoder.decode(exchange.getRequestURI().toString(), StandardCharsets.UTF_8), body,
                exchange.getRequestHeaders().getFirst("Idempotency-Key")));
        byte[] bytes = response.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(bytes);
        }
    }

    private void stub(int status, String json) {
        this.status = status;
        this.response = json;
    }

    private static PaymentRequest request(PaymentMethod method) {
        return new PaymentRequest(42L, new BigDecimal("19.99"), "USD", method, "order-42");
    }

    @Test
    void chargesAConfirmedPaymentIntentWithTheOrderKeyAndMetadata() {
        stub(200, """
                {"id":"pi_123","object":"payment_intent","status":"succeeded","metadata":{"order_id":"42"}}""");

        PaymentResult result = gateway.charge(request(new ProviderPaymentMethod("pm_card_visa")));

        assertThat(result).isEqualTo(PaymentResult.succeeded("pi_123"));
        Call call = calls.get(0);
        assertThat(call.method()).isEqualTo("POST");
        assertThat(call.path()).isEqualTo("/v1/payment_intents");
        assertThat(call.idempotencyKey()).isEqualTo("order-42");
        assertThat(call.body()).contains("amount=1999", "currency=usd", "payment_method=pm_card_visa",
                "confirm=true", "metadata[order_id]=42", "automatic_payment_methods[allow_redirects]=never");
    }

    @Test
    void cardErrorsAreDefiniteDeclines() {
        stub(402, """
                {"error":{"type":"card_error","code":"card_declined","decline_code":"insufficient_funds",
                 "message":"Your card has insufficient funds."}}""");

        assertThat(gateway.charge(request(new ProviderPaymentMethod("pm_x"))))
                .isEqualTo(PaymentResult.failed("insufficient_funds"));
    }

    @Test
    void stripeOutagesAreUnknownNotDeclines() {
        stub(500, """
                {"error":{"type":"api_error","message":"Something went wrong on Stripe's end."}}""");

        PaymentResult result = gateway.charge(request(new ProviderPaymentMethod("pm_x")));

        assertThat(result.isUnknown()).isTrue();
    }

    @Test
    void networkFailuresAreUnknownNotDeclines() {
        stripe.stop(0);

        assertThat(gateway.charge(request(new ProviderPaymentMethod("pm_x"))).isUnknown()).isTrue();
    }

    @Test
    void aRejectedApiKeyIsADefiniteFailure() {
        stub(401, """
                {"error":{"type":"invalid_request_error","message":"Invalid API Key provided"}}""");

        assertThat(gateway.charge(request(new ProviderPaymentMethod("pm_x"))))
                .isEqualTo(PaymentResult.failed("payment_provider_misconfigured"));
    }

    @Test
    void neverSendsRawCardNumbersToStripe() {
        PaymentResult result = gateway.charge(request(new CardDetails("4242424242424242", 12, 2099, "123")));

        assertThat(result).isEqualTo(PaymentResult.failed("raw_card_not_supported"));
        assertThat(calls).isEmpty();
    }

    @Test
    void threeDSecureChallengesAreTreatedAsDeclines() {
        stub(200, """
                {"id":"pi_9","object":"payment_intent","status":"requires_action"}""");

        assertThat(gateway.charge(request(new ProviderPaymentMethod("pm_x"))))
                .isEqualTo(PaymentResult.failed("authentication_required"));
    }

    @Test
    void lookupFindsAChargeByOrderMetadata() {
        stub(200, """
                {"object":"search_result","has_more":false,"url":"/v1/payment_intents/search","data":[
                  {"id":"pi_old","object":"payment_intent","status":"canceled"},
                  {"id":"pi_ok","object":"payment_intent","status":"succeeded"}]}""");

        assertThat(gateway.lookup(42L, "order-42")).isEqualTo(PaymentResult.succeeded("pi_ok"));
        assertThat(calls.get(0).path()).startsWith("/v1/payment_intents/search").contains("metadata['order_id']:'42'");
    }

    @Test
    void lookupWithNoChargeIsAFailureAndWithAnOutageIsUnknown() {
        stub(200, """
                {"object":"search_result","has_more":false,"url":"/v1/payment_intents/search","data":[]}""");
        assertThat(gateway.lookup(42L, "order-42")).isEqualTo(PaymentResult.failed("no_charge_found"));

        stub(503, """
                {"error":{"type":"api_error","message":"unavailable"}}""");
        assertThat(gateway.lookup(42L, "order-42").isUnknown()).isTrue();
    }

    @Test
    void refundsThePaymentIntentWithItsOwnIdempotencyKey() {
        stub(200, """
                {"id":"re_1","object":"refund","status":"succeeded"}""");

        assertThat(gateway.refund("pi_123", new BigDecimal("19.99"), "refund-order-42"))
                .isEqualTo(PaymentResult.succeeded("re_1"));
        assertThat(calls.get(0).body()).contains("payment_intent=pi_123", "amount=1999");
        assertThat(calls.get(0).idempotencyKey()).isEqualTo("refund-order-42");
    }

    @Test
    void convertsAmountsToCents() {
        assertThat(StripePaymentGateway.toMinorUnits(new BigDecimal("10"))).isEqualTo(1000);
        assertThat(StripePaymentGateway.toMinorUnits(new BigDecimal("0.50"))).isEqualTo(50);
    }
}
