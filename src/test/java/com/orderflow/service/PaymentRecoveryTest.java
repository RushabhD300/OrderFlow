package com.orderflow.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import com.orderflow.model.Order;
import com.orderflow.model.PaymentStatus;
import com.orderflow.model.Product;
import com.orderflow.model.User;
import com.orderflow.payment.PaymentGateway;
import com.orderflow.payment.PaymentResult;
import com.orderflow.repository.OrderRepository;
import com.orderflow.support.IntegrationTest;
import com.orderflow.support.TestFixtures;

/** What happens when the payment provider doesn't answer: nothing is assumed, nothing is released twice. */
@IntegrationTest
class PaymentRecoveryTest {

    @MockitoBean
    PaymentGateway gateway;

    @Autowired
    TestFixtures fixtures;
    @Autowired
    CheckoutService checkoutService;
    @Autowired
    CartService cartService;
    @Autowired
    OrderRepository orderRepository;
    @Autowired
    JdbcTemplate jdbc;

    private User alice;
    private Product laptop;

    @BeforeEach
    void setUp() {
        fixtures.reset();
        User admin = fixtures.admin();
        alice = fixtures.customer("alice");
        laptop = fixtures.product(admin, "Laptop", 5, "10.00");
        cartService.addItem(alice.getId(), laptop.getId(), 2);
        when(gateway.name()).thenReturn("test");
        when(gateway.charge(any())).thenThrow(new IllegalStateException("read timed out"));
    }

    private Order timedOutCheckout() {
        Order order = checkoutService.checkout(alice.getId(), "k1", TestFixtures.GOOD_CARD).order();
        // Age it past the reservation timeout so the sweeper picks it up
        Order stored = orderRepository.findById(order.getId()).orElseThrow();
        stored.setOrderDate(LocalDateTime.now().minusHours(1));
        return orderRepository.save(stored);
    }

    private int cartLines() {
        return jdbc.queryForObject("SELECT COUNT(*) FROM cart_items ci JOIN carts c ON ci.cart_id = c.id WHERE c.customer_id = ?",
                Integer.class, alice.getId());
    }

    private PaymentStatus statusOf(Order order) {
        return orderRepository.findById(order.getId()).orElseThrow().getPaymentStatus();
    }

    @Test
    void aTimeoutLeavesTheOrderPendingWithStockStillReserved() {
        Order order = timedOutCheckout();

        assertThat(statusOf(order)).isEqualTo(PaymentStatus.PENDING);
        assertThat(fixtures.stockOf(laptop)).isEqualTo(3);
        // The cart is kept until we know whether the customer paid
        assertThat(cartLines()).isEqualTo(1);
    }

    @Test
    void theSweeperWaitsWhileTheProviderStillHasNoAnswer() {
        Order order = timedOutCheckout();
        when(gateway.lookup(eq(order.getId()), anyString())).thenReturn(PaymentResult.unknown("provider_unavailable"));

        assertThat(checkoutService.releaseAbandonedReservations()).isZero();
        assertThat(statusOf(order)).isEqualTo(PaymentStatus.PENDING);
        assertThat(fixtures.stockOf(laptop)).isEqualTo(3);
    }

    @Test
    void theSweeperSettlesAsPaidWhenTheProviderSaysTheChargeWentThrough() {
        Order order = timedOutCheckout();
        when(gateway.lookup(eq(order.getId()), anyString())).thenReturn(PaymentResult.succeeded("ch_123"));

        assertThat(checkoutService.releaseAbandonedReservations()).isZero();
        assertThat(statusOf(order)).isEqualTo(PaymentStatus.PAID);
        assertThat(fixtures.stockOf(laptop)).isEqualTo(3);
        assertThat(cartLines()).isZero();
    }

    @Test
    void theSweeperReleasesStockWhenTheProviderHasNoCharge() {
        Order order = timedOutCheckout();
        when(gateway.lookup(eq(order.getId()), anyString())).thenReturn(PaymentResult.failed("no_charge_found"));

        assertThat(checkoutService.releaseAbandonedReservations()).isEqualTo(1);
        assertThat(statusOf(order)).isEqualTo(PaymentStatus.FAILED);
        assertThat(fixtures.stockOf(laptop)).isEqualTo(5);
    }

    @Test
    void concurrentSettlesOfTheSameOrderReleaseStockExactlyOnce() throws Exception {
        Order order = timedOutCheckout();
        int racers = 6;
        ExecutorService pool = Executors.newFixedThreadPool(racers);
        CountDownLatch start = new CountDownLatch(1);
        try {
            List<Future<Order>> results = new ArrayList<>();
            for (int i = 0; i < racers; i++) {
                results.add(pool.submit(() -> {
                    start.await();
                    return checkoutService.settle(order.getId(), PaymentResult.failed("card_declined"));
                }));
            }
            start.countDown();
            for (Future<Order> result : results) {
                result.get(30, TimeUnit.SECONDS);
            }
        } finally {
            pool.shutdownNow();
        }

        assertThat(statusOf(order)).isEqualTo(PaymentStatus.FAILED);
        assertThat(fixtures.stockOf(laptop)).isEqualTo(5);
    }
}
