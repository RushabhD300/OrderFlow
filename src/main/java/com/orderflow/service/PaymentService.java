package com.orderflow.service;

import java.math.BigDecimal;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.orderflow.model.Order;
import com.orderflow.model.Payment;
import com.orderflow.model.PaymentStatus;
import com.orderflow.payment.PaymentMethod;
import com.orderflow.payment.PaymentGateway;
import com.orderflow.payment.PaymentRequest;
import com.orderflow.payment.PaymentResult;
import com.orderflow.repository.PaymentRepository;

/** Owns payment records and every call to the external gateway. */
@Service
public class PaymentService {

    private static final Logger log = LoggerFactory.getLogger(PaymentService.class);

    private final PaymentGateway gateway;
    private final PaymentRepository paymentRepository;
    private final String currency;
    private final CheckoutMetrics metrics;

    public PaymentService(PaymentGateway gateway, PaymentRepository paymentRepository,
            @Value("${payment.currency:USD}") String currency, CheckoutMetrics metrics) {
        this.gateway = gateway;
        this.paymentRepository = paymentRepository;
        this.currency = currency;
        this.metrics = metrics;
    }

    /**
     * The client's idempotency key is only unique per customer, so the provider gets a key
     * derived from the order instead: globally unique, and stable for every retry of that order.
     */
    static String gatewayKey(Long orderId) {
        return "order-" + orderId;
    }

    @Transactional
    public Payment startPayment(Order order, PaymentMethod method) {
        Payment payment = new Payment();
        payment.setOrder(order);
        payment.setAmount(order.getTotalAmount());
        payment.setCurrency(currency);
        payment.setStatus(PaymentStatus.PENDING);
        payment.setProvider(gateway.name());
        payment.setIdempotencyKey(gatewayKey(order.getId()));
        payment.setCardLast4(method.last4());
        return paymentRepository.save(payment);
    }

    /** Called outside any database transaction so a slow provider never holds row locks. */
    public PaymentResult charge(Long orderId, BigDecimal amount, PaymentMethod method) {
        try {
            PaymentRequest request = new PaymentRequest(orderId, amount, currency, method, gatewayKey(orderId));
            return metrics.timeGateway(gateway.name(), () -> gateway.charge(request), PaymentResult::success);
        } catch (RuntimeException e) {
            // No answer is not a decline: the charge may have gone through. Leave it for reconcile().
            log.error("Payment gateway error for order {}; outcome unknown", orderId, e);
            return PaymentResult.unknown("gateway_error");
        }
    }

    /** Asks the provider for the outcome of an order's earlier charge attempt. */
    public PaymentResult reconcile(Long orderId) {
        try {
            return gateway.lookup(orderId, gatewayKey(orderId));
        } catch (RuntimeException e) {
            log.warn("Could not reconcile payment for order {}; will retry", orderId, e);
            return PaymentResult.unknown("gateway_error");
        }
    }

    @Transactional
    public void recordResult(Long orderId, PaymentResult result) {
        paymentRepository.findByOrderId(orderId).ifPresent(payment -> {
            payment.setStatus(result.success() ? PaymentStatus.PAID : PaymentStatus.FAILED);
            payment.setProviderReference(result.providerReference());
            payment.setFailureReason(result.failureReason());
        });
    }

    /** Refunds a paid order. Orders placed before payments existed have no record and just succeed. */
    @Transactional
    public PaymentResult refund(Order order) {
        Payment payment = paymentRepository.findByOrderId(order.getId()).orElse(null);
        if (payment == null) {
            return PaymentResult.succeeded(null);
        }
        PaymentResult result = gateway.refund(payment.getProviderReference(), payment.getAmount(),
                "refund-" + payment.getIdempotencyKey());
        if (result.success()) {
            payment.setStatus(PaymentStatus.REFUNDED);
        }
        return result;
    }
}
