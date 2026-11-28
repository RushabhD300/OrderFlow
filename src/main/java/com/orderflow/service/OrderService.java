package com.orderflow.service;

import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.orderflow.dto.request.OrderFilter;
import com.orderflow.exception.InvalidRequestException;
import com.orderflow.exception.InvalidStatusTransitionException;
import com.orderflow.exception.ResourceNotFoundException;
import com.orderflow.model.DeliveryStatus;
import com.orderflow.model.Order;
import com.orderflow.model.OrderItem;
import com.orderflow.model.PaymentStatus;
import com.orderflow.repository.OrderRepository;
import com.orderflow.repository.OrderSpecifications;
import com.orderflow.repository.ProductRepository;

@Service
@Transactional(readOnly = true)
public class OrderService {

    private static final Sort NEWEST_FIRST = Sort.by(Sort.Direction.DESC, "orderDate");

    private final OrderRepository orderRepository;
    private final ProductRepository productRepository;
    private final PaymentService paymentService;

    public OrderService(OrderRepository orderRepository, ProductRepository productRepository,
            PaymentService paymentService) {
        this.orderRepository = orderRepository;
        this.productRepository = productRepository;
        this.paymentService = paymentService;
    }

    public List<Order> forCustomer(Long customerId) {
        return orderRepository.findByCustomerIdOrderByOrderDateDesc(customerId);
    }

    public Page<Order> forCustomer(Long customerId, Pageable pageable) {
        return orderRepository.findByCustomerId(customerId, pageable);
    }

    /** Customers can only see their own orders; anyone else's is reported as not found. */
    public Order getForCustomer(Long customerId, Long orderId) {
        return orderRepository.findByIdAndCustomerId(orderId, customerId)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found"));
    }

    public List<Order> search(OrderFilter filter) {
        validate(filter);
        return orderRepository.findAll(OrderSpecifications.matching(filter), NEWEST_FIRST);
    }

    public Page<Order> search(OrderFilter filter, Pageable pageable) {
        validate(filter);
        return orderRepository.findAll(OrderSpecifications.matching(filter), pageable);
    }

    /**
     * Moves an order along its delivery lifecycle. Re-sending the current status is a no-op,
     * so the call is safe to retry. Cancelling restocks the items and refunds a paid order.
     */
    @Transactional
    public Order updateDeliveryStatus(Long orderId, DeliveryStatus next) {
        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found"));
        DeliveryStatus current = order.getDeliveryStatus();

        if (current == next) {
            return order;
        }
        if (!current.canTransitionTo(next)) {
            throw new InvalidStatusTransitionException(
                    "Order #" + orderId + " cannot move from " + current + " to " + next);
        }
        // Checkout still owns an order whose payment is in flight: it settles it, or the sweeper fails it
        // and releases the stock. Cancelling here as well would release the same stock twice.
        if (order.getPaymentStatus() == PaymentStatus.PENDING) {
            throw new InvalidStatusTransitionException(
                    "Order #" + orderId + " is still waiting for its payment to complete");
        }
        if ((next == DeliveryStatus.SHIPPED || next == DeliveryStatus.DELIVERED)
                && order.getPaymentStatus() != PaymentStatus.PAID) {
            throw new InvalidStatusTransitionException("Order #" + orderId + " has not been paid");
        }

        if (next == DeliveryStatus.CANCELLED) {
            if (order.getPaymentStatus() == PaymentStatus.PAID) {
                if (!paymentService.refund(order).success()) {
                    throw new InvalidStatusTransitionException("Refund failed for order #" + orderId);
                }
                order.setPaymentStatus(PaymentStatus.REFUNDED);
            }
            for (OrderItem item : order.getItems()) {
                productRepository.incrementStock(item.getProduct().getId(), item.getQuantity());
            }
        }

        order.setDeliveryStatus(next);
        return order;
    }

    private static void validate(OrderFilter filter) {
        if (filter.from() != null && filter.to() != null && filter.from().isAfter(filter.to())) {
            throw new InvalidRequestException("To date cannot be earlier than From date");
        }
    }
}
