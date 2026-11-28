package com.orderflow.service;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import io.micrometer.core.instrument.Timer;

import com.orderflow.event.OrderPaidEvent;
import com.orderflow.exception.InsufficientStockException;
import com.orderflow.exception.InvalidRequestException;
import com.orderflow.exception.PaymentFailedException;
import com.orderflow.model.Cart;
import com.orderflow.model.CartItem;
import com.orderflow.model.DeliveryStatus;
import com.orderflow.model.Order;
import com.orderflow.model.OrderItem;
import com.orderflow.model.PaymentStatus;
import com.orderflow.model.Product;
import com.orderflow.payment.PaymentMethod;
import com.orderflow.payment.PaymentResult;
import com.orderflow.repository.CartRepository;
import com.orderflow.repository.OrderRepository;
import com.orderflow.repository.ProductRepository;
import com.orderflow.repository.UserRepository;

/**
 * Turns a cart into a paid order.
 *
 * <ol>
 *   <li>Transaction 1 reserves stock with conditional UPDATEs, so concurrent buyers can never
 *       oversell, then records the order (PENDING payment).</li>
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
    private final CheckoutMetrics metrics;
    private final ApplicationEventPublisher events;

    public CheckoutService(CartRepository cartRepository, ProductRepository productRepository,
            OrderRepository orderRepository, UserRepository userRepository, PaymentService paymentService,
            PlatformTransactionManager transactionManager,
            @Value("${checkout.reservation-timeout:PT15M}") Duration reservationTimeout, CheckoutMetrics metrics,
            ApplicationEventPublisher events) {
        this.cartRepository = cartRepository;
        this.productRepository = productRepository;
        this.orderRepository = orderRepository;
        this.userRepository = userRepository;
        this.paymentService = paymentService;
        this.transaction = new TransactionTemplate(transactionManager);
        this.reservationTimeout = reservationTimeout;
        this.metrics = metrics;
        this.events = events;
    }

    public CheckoutResult checkout(Long customerId, String idempotencyKey, PaymentMethod payment) {
        Timer.Sample sample = metrics.start();
        String outcome = "error";
        try {
            CheckoutResult result = placeOrder(customerId, idempotencyKey, payment);
            outcome = !result.created() ? "replayed"
                    : result.order().getPaymentStatus() == PaymentStatus.PAID ? "paid" : "pending";
            return result;
        } catch (PaymentFailedException e) {
            outcome = "declined";
            throw e;
        } catch (InsufficientStockException e) {
            outcome = "out_of_stock";
            throw e;
        } catch (InvalidRequestException e) {
            outcome = "invalid";
            throw e;
        } finally {
            metrics.recordCheckout(sample, outcome);
        }
    }

    private CheckoutResult placeOrder(Long customerId, String idempotencyKey, PaymentMethod payment) {
        String key = requireValidKey(idempotencyKey);

        Optional<Order> existing = orderRepository.findByCustomerIdAndIdempotencyKey(customerId, key);
        if (existing.isPresent()) {
            return replay(existing.get());
        }

        Reservation reservation;
        try {
            reservation = transaction.execute(status -> reserve(customerId, key, payment));
        } catch (DataIntegrityViolationException e) {
            // A concurrent request with the same key committed first: return its order
            Order winner = orderRepository.findByCustomerIdAndIdempotencyKey(customerId, key)
                    .orElseThrow(() -> e);
            return replay(winner);
        } catch (InsufficientStockException | InvalidRequestException e) {
            // A twin request with the same key may have won while this one was in flight: it took the
            // last unit while this one waited on the product row lock ("sold out"), or it finished and
            // emptied the cart before this one read it ("cart is empty"). Either way its order is
            // committed and visible now, so answer with that order instead of an error for a purchase
            // that went through. Both races were found by the k6 flash-sale test on MySQL.
            Optional<Order> twin = orderRepository.findByCustomerIdAndIdempotencyKey(customerId, key);
            if (twin.isPresent()) {
                return replay(twin.get());
            }
            throw e;
        }

        PaymentResult result = paymentService.charge(reservation.orderId(), reservation.total(), payment);
        if (result.isUnknown()) {
            // The provider never answered. The stock stays reserved and the order PENDING until a
            // webhook or the reservation sweeper learns the real outcome from the provider.
            log.warn("Payment outcome unknown for order {}; leaving it pending", reservation.orderId());
            return new CheckoutResult(orderRepository.findById(reservation.orderId()).orElseThrow(), true);
        }
        Order order = transaction.execute(status -> complete(reservation.orderId(), result));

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
        int released = 0;
        for (Long orderId : stale) {
            // Ask the provider first: a checkout that lost its answer may still have been charged
            PaymentResult actual = paymentService.reconcile(orderId);
            if (actual.isUnknown()) {
                log.warn("Payment for order {} still unknown; will retry on the next sweep", orderId);
                continue;
            }
            PaymentResult outcome = actual.success() ? actual : PaymentResult.failed("abandoned_reservation");
            transaction.executeWithoutResult(status -> complete(orderId, outcome));
            if (!actual.success()) {
                released++;
            }
        }
        if (released > 0) {
            metrics.reservationsReleased(released);
            log.warn("Released stock for {} abandoned checkout(s)", released);
        }
        return released;
    }

    /**
     * Settles a PENDING order with an outcome learned outside the checkout request (e.g. a provider
     * webhook). Safe to call repeatedly and concurrently: only the first call changes anything.
     */
    public Order settle(Long orderId, PaymentResult result) {
        if (result.isUnknown()) {
            throw new IllegalArgumentException("Cannot settle an order with an unknown payment outcome");
        }
        return transaction.execute(status -> complete(orderId, result));
    }

    private Reservation reserve(Long customerId, String key, PaymentMethod payment) {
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
        for (CartItem cartItem : cart.getItems()) {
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

        // Reserve stock before inserting the order. The conditional UPDATE takes an exclusive row
        // lock, so concurrent buyers queue on the product row and the losers see 0 rows updated.
        // Inserting order_items first would take a shared lock on the product (foreign-key check)
        // and two buyers upgrading shared locks to exclusive deadlock on MySQL/InnoDB.
        // Rows are locked in product-id order so carts sharing products can't deadlock each other.
        List<CartItem> byProductId = cart.getItems().stream()
                .sorted(Comparator.comparing(item -> item.getProduct().getId()))
                .toList();
        for (CartItem cartItem : byProductId) {
            Product product = cartItem.getProduct();
            if (productRepository.decrementStock(product.getId(), cartItem.getQuantity()) == 0) {
                throw new InsufficientStockException("Not enough stock available for " + product.getName());
            }
        }

        // A duplicate idempotency key fails here and rolls back the stock reserved above
        orderRepository.saveAndFlush(order);

        paymentService.startPayment(order, payment);
        return new Reservation(order.getId(), total);
    }

    private Order complete(Long orderId, PaymentResult result) {
        Order order = orderRepository.findByIdForUpdate(orderId).orElseThrow();
        if (order.getPaymentStatus() != PaymentStatus.PENDING) {
            return order; // already settled by another path
        }
        paymentService.recordResult(orderId, result);

        if (result.success()) {
            order.setPaymentStatus(PaymentStatus.PAID);
            cartRepository.findByCustomerId(order.getCustomer().getId()).ifPresent(cart -> cart.getItems().clear());
            // Delivered to listeners only if this transaction commits
            events.publishEvent(new OrderPaidEvent(orderId));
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
