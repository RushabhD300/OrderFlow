package com.orderflow.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.Optional;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.context.ApplicationEventPublisher;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.transaction.PlatformTransactionManager;

import com.orderflow.exception.InvalidRequestException;
import com.orderflow.exception.PaymentFailedException;
import com.orderflow.model.Order;
import com.orderflow.model.PaymentStatus;
import com.orderflow.repository.CartRepository;
import com.orderflow.repository.OrderRepository;
import com.orderflow.repository.ProductRepository;
import com.orderflow.repository.UserRepository;
import com.orderflow.support.TestFixtures;

class CheckoutServiceTest {

    private OrderRepository orderRepository;
    private PaymentService paymentService;
    private CheckoutService checkoutService;

    @BeforeEach
    void setUp() {
        orderRepository = mock(OrderRepository.class);
        paymentService = mock(PaymentService.class);
        checkoutService = new CheckoutService(mock(CartRepository.class), mock(ProductRepository.class),
                orderRepository, mock(UserRepository.class), paymentService,
                mock(PlatformTransactionManager.class), Duration.ofMinutes(15),
                new CheckoutMetrics(new SimpleMeterRegistry()), mock(ApplicationEventPublisher.class));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = { "  ", "has spaces", "semi;colon" })
    void rejectsMissingOrMalformedIdempotencyKeys(String key) {
        assertThatThrownBy(() -> checkoutService.checkout(1L, key, TestFixtures.GOOD_CARD))
                .isInstanceOf(InvalidRequestException.class);
    }

    @Test
    void rejectsOverlongIdempotencyKey() {
        assertThatThrownBy(() -> checkoutService.checkout(1L, "k".repeat(65), TestFixtures.GOOD_CARD))
                .isInstanceOf(InvalidRequestException.class);
    }

    @Test
    void replayedKeyReturnsExistingOrderWithoutCharging() {
        Order existing = order(42L, PaymentStatus.PAID);
        when(orderRepository.findByCustomerIdAndIdempotencyKey(1L, "key-1")).thenReturn(Optional.of(existing));

        CheckoutService.CheckoutResult result = checkoutService.checkout(1L, "key-1", TestFixtures.GOOD_CARD);

        assertThat(result.order()).isSameAs(existing);
        assertThat(result.created()).isFalse();
        verify(paymentService, never()).charge(any(), any(), any());
    }

    @Test
    void replayedKeyOfDeclinedCheckoutStaysDeclined() {
        when(orderRepository.findByCustomerIdAndIdempotencyKey(1L, "key-1"))
                .thenReturn(Optional.of(order(42L, PaymentStatus.FAILED)));

        assertThatThrownBy(() -> checkoutService.checkout(1L, "key-1", TestFixtures.GOOD_CARD))
                .isInstanceOf(PaymentFailedException.class);
        verify(paymentService, never()).charge(any(), any(), any());
    }

    @Test
    void twinThatFinishedFirstIsReplayedInsteadOfReportingAnEmptyCart() {
        // Not there at the first look-up; by the time this request reads the cart, its twin has paid
        // and emptied it
        Order twin = order(42L, PaymentStatus.PAID);
        when(orderRepository.findByCustomerIdAndIdempotencyKey(1L, "key-1"))
                .thenReturn(Optional.empty(), Optional.of(twin));

        CheckoutService.CheckoutResult result = checkoutService.checkout(1L, "key-1", TestFixtures.GOOD_CARD);

        assertThat(result.order()).isSameAs(twin);
        assertThat(result.created()).isFalse();
        verify(paymentService, never()).charge(any(), any(), any());
    }

    @Test
    void emptyCartWithoutATwinIsStillAnError() {
        assertThatThrownBy(() -> checkoutService.checkout(1L, "key-1", TestFixtures.GOOD_CARD))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("cart is empty");
    }

    private static Order order(Long id, PaymentStatus status) {
        Order order = new Order();
        order.setId(id);
        order.setPaymentStatus(status);
        return order;
    }
}
