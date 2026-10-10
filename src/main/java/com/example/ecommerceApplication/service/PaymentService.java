package com.example.ecommerceApplication.service;

import java.math.BigDecimal;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.ecommerceApplication.model.Order;
import com.example.ecommerceApplication.model.Payment;
import com.example.ecommerceApplication.model.PaymentStatus;
import com.example.ecommerceApplication.payment.CardDetails;
import com.example.ecommerceApplication.payment.PaymentGateway;
import com.example.ecommerceApplication.payment.PaymentRequest;
import com.example.ecommerceApplication.payment.PaymentResult;
import com.example.ecommerceApplication.repository.PaymentRepository;

/** Owns payment records and every call to the external gateway. */
@Service
public class PaymentService {

    private static final Logger log = LoggerFactory.getLogger(PaymentService.class);

    private final PaymentGateway gateway;
    private final PaymentRepository paymentRepository;
    private final String currency;

    public PaymentService(PaymentGateway gateway, PaymentRepository paymentRepository,
            @Value("${payment.currency:USD}") String currency) {
        this.gateway = gateway;
        this.paymentRepository = paymentRepository;
        this.currency = currency;
    }

    /**
     * The client's idempotency key is only unique per customer, so the provider gets a key
     * derived from the order instead: globally unique, and stable for every retry of that order.
     */
    static String gatewayKey(Long orderId) {
        return "order-" + orderId;
    }

    @Transactional
    public Payment startPayment(Order order, CardDetails card) {
        Payment payment = new Payment();
        payment.setOrder(order);
        payment.setAmount(order.getTotalAmount());
        payment.setCurrency(currency);
        payment.setStatus(PaymentStatus.PENDING);
        payment.setProvider(gateway.name());
        payment.setIdempotencyKey(gatewayKey(order.getId()));
        payment.setCardLast4(card.last4());
        return paymentRepository.save(payment);
    }

    /** Called outside any database transaction so a slow provider never holds row locks. */
    public PaymentResult charge(Long orderId, BigDecimal amount, CardDetails card) {
        try {
            return gateway.charge(new PaymentRequest(orderId, amount, currency, card, gatewayKey(orderId)));
        } catch (RuntimeException e) {
            log.error("Payment gateway error for order {}", orderId, e);
            return PaymentResult.failed("gateway_error");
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
