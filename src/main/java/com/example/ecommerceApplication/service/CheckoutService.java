package com.example.ecommerceApplication.service;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.example.ecommerceApplication.exception.InsufficientStockException;
import com.example.ecommerceApplication.exception.InvalidRequestException;
import com.example.ecommerceApplication.exception.PaymentFailedException;
import com.example.ecommerceApplication.model.Cart;
import com.example.ecommerceApplication.model.CartItems;
import com.example.ecommerceApplication.model.DeliveryStatus;
import com.example.ecommerceApplication.model.Order;
import com.example.ecommerceApplication.model.OrderItem;
import com.example.ecommerceApplication.model.PaymentStatus;
import com.example.ecommerceApplication.model.Product;
import com.example.ecommerceApplication.payment.CardDetails;
import com.example.ecommerceApplication.payment.PaymentResult;
import com.example.ecommerceApplication.repository.CartRepository;
import com.example.ecommerceApplication.repository.OrderRepository;
import com.example.ecommerceApplication.repository.ProductRepository;
import com.example.ecommerceApplication.repository.UserRepository;

/**
 * Turns a cart into a paid order.
 *
 * <ol>
 *   <li>Transaction 1 records the order (PENDING payment) and reserves stock with conditional
 *       UPDATEs, so concurrent buyers can never oversell.</li>
 *   <li>The payment gateway is called with no transaction open.</li>
 *   <li>Transaction 2 marks the order PAID and empties the cart, or marks it FAILED and
 *       releases the reserved stock.</li>
 * </ol>
 *
 * The client's idempotency key is unique per customer in the database, so a retried or
 * double-submitted checkout returns the original order instead of charging twice.
 */
@Service
public class CheckoutService {

    private static final Logger log = LoggerFactory.getLogger(CheckoutService.class);
    private static final int MAX_KEY_LENGTH = 64;

    public record CheckoutResult(Order order, boolean created) {
    }

    private record Reservation(Long orderId, BigDecimal total) {
    }

    private final CartRepository cartRepository;
    private final ProductRepository productRepository;
    private final OrderRepository orderRepository;
    private final UserRepository userRepository;
    private final PaymentService paymentService;
    private final TransactionTemplate transaction;
    private final Duration reservationTimeout;

    public CheckoutService(CartRepository cartRepository, ProductRepository productRepository,
            OrderRepository orderRepository, UserRepository userRepository, PaymentService paymentService,
            PlatformTransactionManager transactionManager,
            @Value("${checkout.reservation-timeout:PT15M}") Duration reservationTimeout) {
        this.cartRepository = cartRepository;
        this.productRepository = productRepository;
        this.orderRepository = orderRepository;
        this.userRepository = userRepository;
        this.paymentService = paymentService;
        this.transaction = new TransactionTemplate(transactionManager);
        this.reservationTimeout = reservationTimeout;
    }

    public CheckoutResult checkout(Long customerId, String idempotencyKey, CardDetails card) {
        String key = requireValidKey(idempotencyKey);

        Optional<Order> existing = orderRepository.findByCustomerIdAndIdempotencyKey(customerId, key);
        if (existing.isPresent()) {
            return replay(existing.get());
        }

        Reservation reservation;
        try {
            reservation = transaction.execute(status -> reserve(customerId, key, card));
        } catch (DataIntegrityViolationException e) {
            // A concurrent request with the same key committed first: return its order
            Order winner = orderRepository.findByCustomerIdAndIdempotencyKey(customerId, key)
                    .orElseThrow(() -> e);
            return replay(winner);
        }

        PaymentResult result = paymentService.charge(reservation.orderId(), reservation.total(), card);
        Order order = transaction.execute(status -> complete(customerId, reservation.orderId(), result));

        if (!result.success()) {
            throw new PaymentFailedException(order.getId(), result.failureReason());
        }
        log.info("Order {} placed and paid by customer {}", order.getId(), customerId);
        return new CheckoutResult(order, true);
    }

    /**
     * Releases stock held by orders whose payment never completed (e.g. the server stopped
     * between reserving stock and hearing back from the gateway).
     */
    @Scheduled(fixedDelayString = "${checkout.reservation-sweep-interval:PT5M}")
    public int releaseAbandonedReservations() {
        LocalDateTime cutoff = LocalDateTime.now().minus(reservationTimeout);
        List<Long> stale = orderRepository.findByPaymentStatusAndOrderDateBefore(PaymentStatus.PENDING, cutoff)
                .stream().map(Order::getId).toList();
        for (Long orderId : stale) {
            transaction.executeWithoutResult(status ->
                    complete(null, orderId, PaymentResult.failed("abandoned_reservation")));
        }
        if (!stale.isEmpty()) {
            log.warn("Released stock for {} abandoned checkout(s)", stale.size());
        }
        return stale.size();
    }

    private Reservation reserve(Long customerId, String key, CardDetails card) {
        Cart cart = cartRepository.findByCustomerId(customerId)
                .filter(c -> !c.getItems().isEmpty())
                .orElseThrow(() -> new InvalidRequestException("Your cart is empty. Please add products before checkout."));

        Order order = new Order();
        order.setCustomer(userRepository.getReferenceById(customerId));
        order.setOrderDate(LocalDateTime.now());
        order.setDeliveryStatus(DeliveryStatus.PENDING);
        order.setPaymentStatus(PaymentStatus.PENDING);
        order.setIdempotencyKey(key);

        BigDecimal total = BigDecimal.ZERO;
        for (CartItems cartItem : cart.getItems()) {
            Product product = cartItem.getProduct();
            if (!product.isActive()) {
                throw new InsufficientStockException(product.getName() + " is no longer available");
            }
            OrderItem orderItem = new OrderItem();
            orderItem.setProduct(product);
            orderItem.setQuantity(cartItem.getQuantity());
            orderItem.setPriceAtOrder(product.getPrice());
            order.addItem(orderItem);
            total = total.add(product.getPrice().multiply(BigDecimal.valueOf(cartItem.getQuantity())));
        }
        order.setTotalAmount(total);

        // Flush now so a duplicate idempotency key fails here, before any stock is touched
        orderRepository.saveAndFlush(order);

        for (CartItems cartItem : cart.getItems()) {
            Product product = cartItem.getProduct();
            if (productRepository.decrementStock(product.getId(), cartItem.getQuantity()) == 0) {
                throw new InsufficientStockException("Not enough stock available for " + product.getName());
            }
        }

        paymentService.startPayment(order, card);
        return new Reservation(order.getId(), total);
    }

    private Order complete(Long customerId, Long orderId, PaymentResult result) {
        Order order = orderRepository.findById(orderId).orElseThrow();
        if (order.getPaymentStatus() != PaymentStatus.PENDING) {
            return order; // already settled by another path
        }
        paymentService.recordResult(orderId, result);

        if (result.success()) {
            order.setPaymentStatus(PaymentStatus.PAID);
            cartRepository.findByCustomerId(customerId).ifPresent(cart -> cart.getItems().clear());
        } else {
            order.setPaymentStatus(PaymentStatus.FAILED);
            order.setDeliveryStatus(DeliveryStatus.CANCELLED);
            for (OrderItem item : order.getItems()) {
                productRepository.incrementStock(item.getProduct().getId(), item.getQuantity());
            }
        }
        return order;
    }

    private static CheckoutResult replay(Order order) {
        if (order.getPaymentStatus() == PaymentStatus.FAILED) {
            throw new PaymentFailedException(order.getId(), "this checkout was already attempted and declined");
        }
        return new CheckoutResult(order, false);
    }

    private static String requireValidKey(String key) {
        if (key == null || key.isBlank() || key.length() > MAX_KEY_LENGTH || !key.matches("[A-Za-z0-9_-]+")) {
            throw new InvalidRequestException("A valid idempotency key (1-64 letters, digits, '-' or '_') is required");
        }
        return key;
    }
}
