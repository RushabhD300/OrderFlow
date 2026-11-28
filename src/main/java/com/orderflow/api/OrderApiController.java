package com.orderflow.api;

import java.time.LocalDate;

import org.springframework.data.domain.Sort;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.orderflow.dto.request.CheckoutRequest;
import com.orderflow.dto.request.OrderFilter;
import com.orderflow.dto.response.OrderResponse;
import com.orderflow.dto.response.PageResponse;
import com.orderflow.dto.request.UpdateOrderStatusRequest;
import com.orderflow.model.DeliveryStatus;
import com.orderflow.model.PaymentStatus;
import com.orderflow.security.AppUserDetails;
import com.orderflow.service.CheckoutService;
import com.orderflow.service.CheckoutService.CheckoutResult;
import com.orderflow.service.OrderService;

import jakarta.validation.Valid;

@RestController
public class OrderApiController {

    private static final Sort NEWEST_FIRST = Sort.by(Sort.Direction.DESC, "orderDate");

    private final CheckoutService checkoutService;
    private final OrderService orderService;

    public OrderApiController(CheckoutService checkoutService, OrderService orderService) {
        this.checkoutService = checkoutService;
        this.orderService = orderService;
    }

    /**
     * Places and pays for the current cart. Clients generate one Idempotency-Key per checkout
     * attempt and resend it on retry: 201 means a new paid order, 200 means the original order
     * for that key (nothing was charged again), 402 means the card was declined, and 202 means
     * the provider didn't answer: the order is PENDING and settles once the outcome is known.
     */
    @PostMapping("/api/v1/checkout")
    public ResponseEntity<OrderResponse> checkout(@AuthenticationPrincipal AppUserDetails user,
            @RequestHeader("Idempotency-Key") String idempotencyKey, @Valid @RequestBody CheckoutRequest request) {
        CheckoutResult result = checkoutService.checkout(user.getId(), idempotencyKey, request.toPaymentMethod());
        HttpStatus status = !result.created() ? HttpStatus.OK
                : result.order().getPaymentStatus() == PaymentStatus.PAID ? HttpStatus.CREATED : HttpStatus.ACCEPTED;
        return ResponseEntity.status(status).body(OrderResponse.from(result.order()));
    }

    @GetMapping("/api/v1/orders")
    public PageResponse<OrderResponse> myOrders(@AuthenticationPrincipal AppUserDetails user,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(orderService.forCustomer(user.getId(), ApiPaging.of(page, size, NEWEST_FIRST)),
                OrderResponse::from);
    }

    @GetMapping("/api/v1/orders/{id}")
    public OrderResponse myOrder(@AuthenticationPrincipal AppUserDetails user, @PathVariable Long id) {
        return OrderResponse.from(orderService.getForCustomer(user.getId(), id));
    }

    @GetMapping("/api/v1/admin/orders")
    public PageResponse<OrderResponse> search(
            @RequestParam(required = false) DeliveryStatus status,
            @RequestParam(required = false) PaymentStatus paymentStatus,
            @RequestParam(required = false) String customer,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        OrderFilter filter = new OrderFilter(status, paymentStatus, customer, from, to);
        return PageResponse.from(orderService.search(filter, ApiPaging.of(page, size, NEWEST_FIRST)),
                OrderResponse::from);
    }

    @PatchMapping("/api/v1/admin/orders/{id}/status")
    public OrderResponse updateStatus(@PathVariable Long id, @Valid @RequestBody UpdateOrderStatusRequest request) {
        return OrderResponse.from(orderService.updateDeliveryStatus(id, request.status()));
    }
}
