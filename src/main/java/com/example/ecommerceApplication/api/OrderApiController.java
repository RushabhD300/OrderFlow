package com.example.ecommerceApplication.api;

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

import com.example.ecommerceApplication.dto.CheckoutRequest;
import com.example.ecommerceApplication.dto.OrderFilter;
import com.example.ecommerceApplication.dto.OrderResponse;
import com.example.ecommerceApplication.dto.PageResponse;
import com.example.ecommerceApplication.dto.UpdateOrderStatusRequest;
import com.example.ecommerceApplication.model.DeliveryStatus;
import com.example.ecommerceApplication.model.PaymentStatus;
import com.example.ecommerceApplication.security.AppUserDetails;
import com.example.ecommerceApplication.service.CheckoutService;
import com.example.ecommerceApplication.service.CheckoutService.CheckoutResult;
import com.example.ecommerceApplication.service.OrderService;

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
     * attempt and resend it on retry: 201 means a new order, 200 means the original order
     * for that key (nothing was charged again), 402 means the card was declined.
     */
    @PostMapping("/api/v1/checkout")
    public ResponseEntity<OrderResponse> checkout(@AuthenticationPrincipal AppUserDetails user,
            @RequestHeader("Idempotency-Key") String idempotencyKey, @Valid @RequestBody CheckoutRequest request) {
        CheckoutResult result = checkoutService.checkout(user.getId(), idempotencyKey, request.toCard());
        return ResponseEntity.status(result.created() ? HttpStatus.CREATED : HttpStatus.OK)
                .body(OrderResponse.from(result.order()));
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
