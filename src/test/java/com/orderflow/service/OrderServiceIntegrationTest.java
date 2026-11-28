package com.orderflow.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.time.LocalDateTime;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.orderflow.dto.request.OrderFilter;
import com.orderflow.exception.InvalidRequestException;
import com.orderflow.exception.InvalidStatusTransitionException;
import com.orderflow.model.DeliveryStatus;
import com.orderflow.model.Order;
import com.orderflow.model.PaymentStatus;
import com.orderflow.model.Product;
import com.orderflow.model.User;
import com.orderflow.repository.OrderRepository;
import com.orderflow.repository.PaymentRepository;
import com.orderflow.support.IntegrationTest;
import com.orderflow.support.TestFixtures;

@IntegrationTest
class OrderServiceIntegrationTest {

    @Autowired
    TestFixtures fixtures;
    @Autowired
    OrderService orderService;
    @Autowired
    CheckoutService checkoutService;
    @Autowired
    CartService cartService;
    @Autowired
    PaymentRepository paymentRepository;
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
    }

    private Order paidOrder(int quantity) {
        cartService.addItem(alice.getId(), laptop.getId(), quantity);
        return checkoutService.checkout(alice.getId(), "key-" + System.nanoTime(), TestFixtures.GOOD_CARD).order();
    }

    @Test
    void paidOrderMovesThroughShippedToDelivered() {
        Order order = paidOrder(1);

        assertThat(orderService.updateDeliveryStatus(order.getId(), DeliveryStatus.SHIPPED).getDeliveryStatus())
                .isEqualTo(DeliveryStatus.SHIPPED);
        assertThat(orderService.updateDeliveryStatus(order.getId(), DeliveryStatus.DELIVERED).getDeliveryStatus())
                .isEqualTo(DeliveryStatus.DELIVERED);

        assertThatThrownBy(() -> orderService.updateDeliveryStatus(order.getId(), DeliveryStatus.PENDING))
                .isInstanceOf(InvalidStatusTransitionException.class);
    }

    @Test
    void repeatingTheCurrentStatusIsANoOp() {
        Order order = paidOrder(1);
        orderService.updateDeliveryStatus(order.getId(), DeliveryStatus.DELIVERED);

        assertThat(orderService.updateDeliveryStatus(order.getId(), DeliveryStatus.DELIVERED).getDeliveryStatus())
                .isEqualTo(DeliveryStatus.DELIVERED);
    }

    @Test
    void cancellingAPaidOrderRefundsAndRestocks() {
        Order order = paidOrder(2);
        assertThat(fixtures.stockOf(laptop)).isEqualTo(3);

        Order cancelled = orderService.updateDeliveryStatus(order.getId(), DeliveryStatus.CANCELLED);

        assertThat(cancelled.getPaymentStatus()).isEqualTo(PaymentStatus.REFUNDED);
        assertThat(paymentRepository.findByOrderId(order.getId()).orElseThrow().getStatus())
                .isEqualTo(PaymentStatus.REFUNDED);
        assertThat(fixtures.stockOf(laptop)).isEqualTo(5);
    }

    @Test
    void orderWithPaymentInFlightCannotBeCancelledAndIsSettledFromTheProvider() {
        Order order = paidOrder(2);
        // Simulate a checkout whose gateway call never returned: payment still PENDING, stock reserved
        Order inFlight = orderRepository.findById(order.getId()).orElseThrow();
        inFlight.setPaymentStatus(PaymentStatus.PENDING);
        inFlight.setOrderDate(LocalDateTime.now().minusHours(1));
        orderRepository.save(inFlight);
        assertThat(fixtures.stockOf(laptop)).isEqualTo(3);

        assertThatThrownBy(() -> orderService.updateDeliveryStatus(order.getId(), DeliveryStatus.CANCELLED))
                .isInstanceOf(InvalidStatusTransitionException.class);
        assertThat(fixtures.stockOf(laptop)).isEqualTo(3);

        // The sweeper asks the provider, learns the charge went through, and settles the order as paid
        assertThat(checkoutService.releaseAbandonedReservations()).isZero();
        assertThat(orderRepository.findById(order.getId()).orElseThrow().getPaymentStatus()).isEqualTo(PaymentStatus.PAID);
        assertThat(fixtures.stockOf(laptop)).isEqualTo(3);

        // Now it can be cancelled: refunded and restocked exactly once
        orderService.updateDeliveryStatus(order.getId(), DeliveryStatus.CANCELLED);
        assertThat(fixtures.stockOf(laptop)).isEqualTo(5);
    }

    @Test
    void customersOnlySeeTheirOwnOrders() {
        Order order = paidOrder(1);
        User bob = fixtures.customer("bob");

        assertThat(orderService.forCustomer(bob.getId())).isEmpty();
        assertThatThrownBy(() -> orderService.getForCustomer(bob.getId(), order.getId()))
                .hasMessage("Order not found");
    }

    @Test
    void adminSearchCombinesFilters() {
        paidOrder(1);
        LocalDate today = LocalDate.now();

        assertThat(orderService.search(new OrderFilter(DeliveryStatus.PENDING, PaymentStatus.PAID, "ALI", today, today)))
                .hasSize(1);
        assertThat(orderService.search(new OrderFilter(DeliveryStatus.DELIVERED, null, null, null, null))).isEmpty();
        assertThat(orderService.search(new OrderFilter(null, null, "bob", null, null))).isEmpty();
        assertThat(orderService.search(new OrderFilter(null, null, null, today.plusDays(1), null))).isEmpty();
        assertThatThrownBy(() -> orderService.search(new OrderFilter(null, null, null, today, today.minusDays(1))))
                .isInstanceOf(InvalidRequestException.class);
    }
}
