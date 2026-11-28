package com.orderflow.event;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.after;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import com.orderflow.exception.PaymentFailedException;
import com.orderflow.model.Order;
import com.orderflow.model.Product;
import com.orderflow.model.User;
import com.orderflow.payment.CardDetails;
import com.orderflow.service.CartService;
import com.orderflow.service.CheckoutService;
import com.orderflow.support.IntegrationTest;
import com.orderflow.support.TestFixtures;

@IntegrationTest
class OrderConfirmationListenerTest {

    @MockitoBean
    JavaMailSender mailSender;

    @Autowired
    TestFixtures fixtures;
    @Autowired
    CheckoutService checkoutService;
    @Autowired
    CartService cartService;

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

    @Test
    void paidOrderEmailsTheCustomerAfterCommitOffTheRequestThread() {
        Order order = checkoutService.checkout(alice.getId(), "k1", TestFixtures.GOOD_CARD).order();

        ArgumentCaptor<SimpleMailMessage> sent = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender, timeout(5000)).send(sent.capture());
        SimpleMailMessage message = sent.getValue();
        assertThat(message.getTo()).containsExactly("alice@example.com");
        assertThat(message.getSubject()).isEqualTo("Order #" + order.getId() + " confirmed");
        assertThat(message.getText()).contains("2 x Laptop").contains("Total: $20.00");
    }

    @Test
    void declinedCheckoutSendsNothing() {
        CardDetails declined = new CardDetails("4000000000000002", 12, 2099, "123");
        assertThatThrownBy(() -> checkoutService.checkout(alice.getId(), "k2", declined))
                .isInstanceOf(PaymentFailedException.class);

        verify(mailSender, after(500).never()).send(any(SimpleMailMessage.class));
    }

    @Test
    void replayingACheckoutDoesNotEmailAgain() {
        checkoutService.checkout(alice.getId(), "k3", TestFixtures.GOOD_CARD);
        verify(mailSender, timeout(5000)).send(any(SimpleMailMessage.class));

        checkoutService.checkout(alice.getId(), "k3", TestFixtures.GOOD_CARD);
        verify(mailSender, after(500).times(1)).send(any(SimpleMailMessage.class));
    }
}
