package com.orderflow.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.orderflow.exception.InsufficientStockException;
import com.orderflow.exception.PaymentFailedException;
import com.orderflow.model.Product;
import com.orderflow.model.User;
import com.orderflow.payment.CardDetails;
import com.orderflow.support.IntegrationTest;
import com.orderflow.support.TestFixtures;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;

@IntegrationTest
class CheckoutMetricsTest {

    private static final CardDetails DECLINED = new CardDetails("4000000000000002", 12, 2099, "123");

    @Autowired
    TestFixtures fixtures;
    @Autowired
    CheckoutService checkoutService;
    @Autowired
    CartService cartService;
    @Autowired
    MeterRegistry registry;

    private User alice;
    private Product laptop;

    @BeforeEach
    void setUp() {
        fixtures.reset();
        User admin = fixtures.admin();
        alice = fixtures.customer("alice");
        laptop = fixtures.product(admin, "Laptop", 1, "10.00");
    }

    // Meters live for the whole test context, so assert on the change
    private long checkouts(String outcome) {
        Timer timer = registry.find("orderflow.checkout").tag("outcome", outcome).timer();
        return timer == null ? 0 : timer.count();
    }

    private long gatewayCalls(String result) {
        Timer timer = registry.find("orderflow.payment.gateway").tag("result", result).timer();
        return timer == null ? 0 : timer.count();
    }

    @Test
    void everyCheckoutOutcomeAndGatewayCallIsRecorded() {
        long paid = checkouts("paid"), replayed = checkouts("replayed"), declined = checkouts("declined"),
                outOfStock = checkouts("out_of_stock"), success = gatewayCalls("success"), failure = gatewayCalls("failure");

        // Both carts hold the last unit; whoever pays first gets it
        User bob = fixtures.customer("bob");
        cartService.addItem(bob.getId(), laptop.getId(), 1);
        cartService.addItem(alice.getId(), laptop.getId(), 1);
        assertThatThrownBy(() -> checkoutService.checkout(alice.getId(), "k1", DECLINED))
                .isInstanceOf(PaymentFailedException.class);
        checkoutService.checkout(alice.getId(), "k2", TestFixtures.GOOD_CARD);
        checkoutService.checkout(alice.getId(), "k2", TestFixtures.GOOD_CARD);

        assertThatThrownBy(() -> checkoutService.checkout(bob.getId(), "k3", TestFixtures.GOOD_CARD))
                .isInstanceOf(InsufficientStockException.class);

        assertThat(checkouts("declined") - declined).isEqualTo(1);
        assertThat(checkouts("paid") - paid).isEqualTo(1);
        assertThat(checkouts("replayed") - replayed).isEqualTo(1);
        assertThat(checkouts("out_of_stock") - outOfStock).isEqualTo(1);
        // The replay and the out-of-stock attempt never reach the gateway
        assertThat(gatewayCalls("failure") - failure).isEqualTo(1);
        assertThat(gatewayCalls("success") - success).isEqualTo(1);
    }
}
