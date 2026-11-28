package com.orderflow.event;

import java.text.NumberFormat;
import java.util.Locale;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import com.orderflow.config.AsyncConfig;
import com.orderflow.model.Order;
import com.orderflow.model.OrderItem;
import com.orderflow.repository.OrderRepository;

import io.micrometer.core.instrument.MeterRegistry;

/**
 * Emails the customer once their order is paid.
 *
 * AFTER_COMMIT means a rolled-back checkout never sends anything; @Async keeps the SMTP call off
 * the request thread. A failure is logged and counted but can't affect the order. The trade-off:
 * an event in memory is lost if the process dies between commit and send. A transactional outbox
 * (write the event to a table in the same transaction, deliver it from a poller) would close that
 * gap and is the next step if notifications become critical.
 *
 * Without SMTP settings (spring.mail.host) there is no JavaMailSender and the email is only logged.
 */
@Component
public class OrderConfirmationListener {

    private static final Logger log = LoggerFactory.getLogger(OrderConfirmationListener.class);

    private final OrderRepository orderRepository;
    private final ObjectProvider<JavaMailSender> mailSender;
    private final MeterRegistry meterRegistry;
    private final String from;

    public OrderConfirmationListener(OrderRepository orderRepository, ObjectProvider<JavaMailSender> mailSender,
            MeterRegistry meterRegistry, @Value("${app.mail.from:orders@orderflow.local}") String from) {
        this.orderRepository = orderRepository;
        this.mailSender = mailSender;
        this.meterRegistry = meterRegistry;
        this.from = from;
    }

    @Async(AsyncConfig.NOTIFICATION_EXECUTOR)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW, readOnly = true)
    public void onOrderPaid(OrderPaidEvent event) {
        String result = "sent";
        try {
            Order order = orderRepository.findById(event.orderId()).orElseThrow();
            SimpleMailMessage message = confirmation(order);
            JavaMailSender sender = mailSender.getIfAvailable();
            if (sender == null) {
                result = "logged";
                log.info("Order confirmation for order {} (no SMTP configured):\n{}", order.getId(), message.getText());
            } else {
                sender.send(message);
                log.info("Sent order confirmation for order {}", order.getId());
            }
        } catch (RuntimeException e) {
            result = "failed";
            log.error("Could not send order confirmation for order {}", event.orderId(), e);
        } finally {
            meterRegistry.counter("orderflow.notifications", "type", "order_confirmation", "result", result).increment();
        }
    }

    private SimpleMailMessage confirmation(Order order) {
        NumberFormat money = NumberFormat.getCurrencyInstance(Locale.US);
        StringBuilder body = new StringBuilder()
                .append("Hi ").append(order.getCustomer().getUserName()).append(",\n\n")
                .append("Thanks for your order! Payment received for order #").append(order.getId()).append(".\n\n");
        for (OrderItem item : order.getItems()) {
            body.append("  ").append(item.getQuantity()).append(" x ").append(item.getProduct().getName())
                    .append("  ").append(money.format(item.getPriceAtOrder())).append('\n');
        }
        body.append("\nTotal: ").append(money.format(order.getTotalAmount())).append("\n\n— OrderFlow\n");

        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(from);
        message.setTo(order.getCustomer().getEmail());
        message.setSubject("Order #" + order.getId() + " confirmed");
        message.setText(body.toString());
        return message;
    }
}
