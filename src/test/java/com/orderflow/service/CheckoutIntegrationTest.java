package com.orderflow.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.orderflow.exception.InsufficientStockException;
import com.orderflow.exception.InvalidRequestException;
import com.orderflow.exception.PaymentFailedException;
import com.orderflow.model.DeliveryStatus;
import com.orderflow.model.Order;
import com.orderflow.model.OrderItem;
import com.orderflow.model.Payment;
import com.orderflow.model.PaymentStatus;
import com.orderflow.model.Product;
import com.orderflow.model.User;
import com.orderflow.repository.OrderRepository;
import com.orderflow.repository.PaymentRepository;
import com.orderflow.repository.ProductRepository;
import com.orderflow.service.CheckoutService.CheckoutResult;
import com.orderflow.support.IntegrationTest;
import com.orderflow.support.TestFixtures;

@IntegrationTest
class CheckoutIntegrationTest {

    @Autowired
    TestFixtures fixtures;
    @Autowired
    CheckoutService checkoutService;
    @Autowired
    CartService cartService;
    @Autowired
    OrderRepository orderRepository;
    @Autowired
    PaymentRepository paymentRepository;
    @Autowired
    ProductRepository productRepository;

    private User admin;

    @BeforeEach
    void setUp() {
        fixtures.reset();
        admin = fixtures.admin();
    }

    @Test
    void successfulCheckoutChargesReservesStockAndEmptiesCart() {
        User alice = fixtures.customer("alice");
        Product laptop = fixtures.product(admin, "Laptop", 5, "999.99");
        cartService.addItem(alice.getId(), laptop.getId(), 2);

        CheckoutResult result = checkoutService.checkout(alice.getId(), "key-1", TestFixtures.GOOD_CARD);

        Order order = orderRepository.findById(result.order().getId()).orElseThrow();
        assertThat(result.created()).isTrue();
        assertThat(order.getPaymentStatus()).isEqualTo(PaymentStatus.PAID);
        assertThat(order.getDeliveryStatus()).isEqualTo(DeliveryStatus.PENDING);
        assertThat(order.getTotalAmount()).isEqualByComparingTo("1999.98");
        assertThat(fixtures.stockOf(laptop)).isEqualTo(3);
        assertThat(fixtures.cartLines(alice)).isZero();

        Payment payment = paymentRepository.findByOrderId(order.getId()).orElseThrow();
        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.PAID);
        assertThat(payment.getCardLast4()).isEqualTo("4242");
        assertThat(payment.getProviderReference()).startsWith("mock_ch_");
    }

    @Test
    void declinedPaymentCancelsOrderReleasesStockAndKeepsCart() {
        User alice = fixtures.customer("alice");
        Product laptop = fixtures.product(admin, "Laptop", 5, "999.99");
        cartService.addItem(alice.getId(), laptop.getId(), 2);

        assertThatThrownBy(() -> checkoutService.checkout(alice.getId(), "key-1", TestFixtures.DECLINED_CARD))
                .isInstanceOf(PaymentFailedException.class)
                .hasMessageContaining("card_declined");

        Order order = orderRepository.findAll().get(0);
        assertThat(order.getPaymentStatus()).isEqualTo(PaymentStatus.FAILED);
        assertThat(order.getDeliveryStatus()).isEqualTo(DeliveryStatus.CANCELLED);
        assertThat(fixtures.stockOf(laptop)).isEqualTo(5);
        assertThat(fixtures.cartLines(alice)).isEqualTo(1);
    }

    @Test
    void retryWithSameKeyReturnsOriginalOrderAndDoesNotChargeTwice() {
        User alice = fixtures.customer("alice");
        Product laptop = fixtures.product(admin, "Laptop", 5, "10.00");
        cartService.addItem(alice.getId(), laptop.getId(), 1);
        CheckoutResult first = checkoutService.checkout(alice.getId(), "key-1", TestFixtures.GOOD_CARD);

        // The customer refills the cart, then their browser resubmits the old checkout form
        cartService.addItem(alice.getId(), laptop.getId(), 1);
        CheckoutResult retry = checkoutService.checkout(alice.getId(), "key-1", TestFixtures.GOOD_CARD);

        assertThat(retry.created()).isFalse();
        assertThat(retry.order().getId()).isEqualTo(first.order().getId());
        assertThat(orderRepository.count()).isEqualTo(1);
        assertThat(paymentRepository.count()).isEqualTo(1);
        assertThat(fixtures.stockOf(laptop)).isEqualTo(4);
    }

    @Test
    void sameKeyIsScopedPerCustomer() {
        User alice = fixtures.customer("alice");
        User bob = fixtures.customer("bob");
        Product laptop = fixtures.product(admin, "Laptop", 5, "10.00");
        cartService.addItem(alice.getId(), laptop.getId(), 1);
        cartService.addItem(bob.getId(), laptop.getId(), 1);

        checkoutService.checkout(alice.getId(), "shared-key", TestFixtures.GOOD_CARD);
        CheckoutResult bobs = checkoutService.checkout(bob.getId(), "shared-key", TestFixtures.GOOD_CARD);

        assertThat(bobs.created()).isTrue();
        assertThat(orderRepository.count()).isEqualTo(2);
    }

    @Test
    void emptyCartIsRejected() {
        User alice = fixtures.customer("alice");
        assertThatThrownBy(() -> checkoutService.checkout(alice.getId(), "key-1", TestFixtures.GOOD_CARD))
                .isInstanceOf(InvalidRequestException.class);
        assertThat(orderRepository.count()).isZero();
    }

    @Test
    void stockShortageRollsBackTheWholeOrder() {
        User alice = fixtures.customer("alice");
        Product laptop = fixtures.product(admin, "Laptop", 5, "10.00");
        Product mouse = fixtures.product(admin, "Mouse", 5, "1.00");
        cartService.addItem(alice.getId(), laptop.getId(), 1);
        cartService.addItem(alice.getId(), mouse.getId(), 3);
        // Stock drops after the items were added to the cart
        mouse.setQuantity(2);
        productRepository.save(mouse);

        assertThatThrownBy(() -> checkoutService.checkout(alice.getId(), "key-1", TestFixtures.GOOD_CARD))
                .isInstanceOf(InsufficientStockException.class);

        assertThat(orderRepository.count()).isZero();
        assertThat(paymentRepository.count()).isZero();
        assertThat(fixtures.stockOf(laptop)).isEqualTo(5);
        assertThat(fixtures.stockOf(mouse)).isEqualTo(2);
    }

    @Test
    void concurrentBuyersCannotOversellTheLastUnit() throws Exception {
        Product lastOne = fixtures.product(admin, "Console", 1, "499.00");
        int buyers = 10;
        List<User> customers = new ArrayList<>();
        for (int i = 0; i < buyers; i++) {
            User customer = fixtures.customer("buyer" + i);
            cartService.addItem(customer.getId(), lastOne.getId(), 1);
            customers.add(customer);
        }

        List<Callable<CheckoutResult>> attempts = customers.stream()
                .<Callable<CheckoutResult>>map(c -> () -> checkoutService.checkout(c.getId(),
                        UUID.randomUUID().toString(), TestFixtures.GOOD_CARD))
                .toList();
        List<Outcome> outcomes = runConcurrently(attempts);

        assertThat(outcomes.stream().filter(o -> o.result != null)).hasSize(1);
        assertThat(outcomes.stream().filter(o -> o.error instanceof InsufficientStockException)).hasSize(buyers - 1);
        assertThat(fixtures.stockOf(lastOne)).isZero();
        assertThat(orderRepository.count()).isEqualTo(1);
    }

    @Test
    void concurrentDoubleSubmitsWithSameKeyCreateOneOrderAndOnePayment() throws Exception {
        User alice = fixtures.customer("alice");
        Product laptop = fixtures.product(admin, "Laptop", 10, "10.00");
        cartService.addItem(alice.getId(), laptop.getId(), 1);

        List<Callable<CheckoutResult>> attempts = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            attempts.add(() -> checkoutService.checkout(alice.getId(), "double-click", TestFixtures.GOOD_CARD));
        }
        List<Outcome> outcomes = runConcurrently(attempts);

        assertThat(outcomes).allSatisfy(o -> assertThat(o.error).isNull());
        assertThat(outcomes.stream().map(o -> o.result.order().getId()).distinct()).hasSize(1);
        assertThat(outcomes.stream().filter(o -> o.result.created())).hasSize(1);
        assertThat(orderRepository.count()).isEqualTo(1);
        assertThat(paymentRepository.count()).isEqualTo(1);
        assertThat(fixtures.stockOf(laptop)).isEqualTo(9);
    }

    @Test
    void doubleSubmitForTheLastUnitNeverAnswersSoldOutToTheBuyerWhoGotIt() throws Exception {
        // Found by the k6 flash-sale test: the twin request waits on the product row lock, then sees
        // stock 0 and must replay the order its twin just placed instead of reporting "sold out".
        for (int round = 0; round < 5; round++) {
            fixtures.reset();
            admin = fixtures.admin();
            User alice = fixtures.customer("alice");
            Product lastOne = fixtures.product(admin, "Console", 1, "499.00");
            cartService.addItem(alice.getId(), lastOne.getId(), 1);

            List<Callable<CheckoutResult>> attempts = new ArrayList<>();
            for (int i = 0; i < 4; i++) {
                attempts.add(() -> checkoutService.checkout(alice.getId(), "double-click", TestFixtures.GOOD_CARD));
            }
            List<Outcome> outcomes = runConcurrently(attempts);

            assertThat(outcomes).allSatisfy(o -> assertThat(o.error).isNull());
            assertThat(outcomes.stream().map(o -> o.result.order().getId()).distinct()).hasSize(1);
            assertThat(paymentRepository.count()).isEqualTo(1);
            assertThat(fixtures.stockOf(lastOne)).isZero();
        }
    }

    @Test
    void abandonedReservationsAreReleased() {
        User alice = fixtures.customer("alice");
        Product laptop = fixtures.product(admin, "Laptop", 3, "10.00");
        // Simulates a crash after stock was reserved but before the payment result was recorded
        Order stale = new Order();
        stale.setCustomer(alice);
        stale.setOrderDate(LocalDateTime.now().minusHours(1));
        stale.setDeliveryStatus(DeliveryStatus.PENDING);
        stale.setPaymentStatus(PaymentStatus.PENDING);
        stale.setTotalAmount(new BigDecimal("20.00"));
        OrderItem item = new OrderItem();
        item.setProduct(laptop);
        item.setQuantity(2);
        item.setPriceAtOrder(new BigDecimal("10.00"));
        stale.addItem(item);
        orderRepository.save(stale);
        productRepository.decrementStock(laptop.getId(), 2);

        assertThat(checkoutService.releaseAbandonedReservations()).isEqualTo(1);

        Order released = orderRepository.findById(stale.getId()).orElseThrow();
        assertThat(released.getPaymentStatus()).isEqualTo(PaymentStatus.FAILED);
        assertThat(released.getDeliveryStatus()).isEqualTo(DeliveryStatus.CANCELLED);
        assertThat(fixtures.stockOf(laptop)).isEqualTo(3);
        assertThat(checkoutService.releaseAbandonedReservations()).isZero();
    }

    private record Outcome(CheckoutResult result, Throwable error) {
    }

    private static List<Outcome> runConcurrently(List<Callable<CheckoutResult>> tasks) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(tasks.size());
        CountDownLatch start = new CountDownLatch(1);
        try {
            List<Future<CheckoutResult>> futures = new ArrayList<>();
            for (Callable<CheckoutResult> task : tasks) {
                futures.add(pool.submit(() -> {
                    start.await();
                    return task.call();
                }));
            }
            start.countDown();
            List<Outcome> outcomes = new ArrayList<>();
            for (Future<CheckoutResult> future : futures) {
                try {
                    outcomes.add(new Outcome(future.get(30, TimeUnit.SECONDS), null));
                } catch (java.util.concurrent.ExecutionException e) {
                    outcomes.add(new Outcome(null, e.getCause()));
                }
            }
            return outcomes;
        } finally {
            pool.shutdownNow();
        }
    }
}
