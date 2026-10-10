package com.example.ecommerceApplication.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.example.ecommerceApplication.dto.OrderFilter;
import com.example.ecommerceApplication.exception.InvalidRequestException;
import com.example.ecommerceApplication.exception.InvalidStatusTransitionException;
import com.example.ecommerceApplication.model.DeliveryStatus;
import com.example.ecommerceApplication.model.Order;
import com.example.ecommerceApplication.model.PaymentStatus;
import com.example.ecommerceApplication.model.Product;
import com.example.ecommerceApplication.model.User;
import com.example.ecommerceApplication.repository.PaymentRepository;
import com.example.ecommerceApplication.support.IntegrationTest;
import com.example.ecommerceApplication.support.TestFixtures;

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
