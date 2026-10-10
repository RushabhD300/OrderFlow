package com.example.ecommerceApplication.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import com.example.ecommerceApplication.model.DeliveryStatus;
import com.example.ecommerceApplication.model.Order;
import com.example.ecommerceApplication.model.OrderItem;
import com.example.ecommerceApplication.model.PaymentStatus;

public record OrderResponse(Long id, String customer, LocalDateTime orderDate, DeliveryStatus deliveryStatus,
        PaymentStatus paymentStatus, BigDecimal totalAmount, List<Item> items) {

    public record Item(Long productId, String productName, Integer quantity, BigDecimal priceAtOrder,
            BigDecimal subtotal) {
    }

    public static OrderResponse from(Order o) {
        List<Item> items = o.getItems().stream().map(OrderResponse::item).toList();
        return new OrderResponse(o.getId(), o.getCustomer().getUserName(), o.getOrderDate(),
                o.getDeliveryStatus(), o.getPaymentStatus(), o.getTotalAmount(), items);
    }

    private static Item item(OrderItem oi) {
        return new Item(oi.getProduct().getId(), oi.getProduct().getName(), oi.getQuantity(),
                oi.getPriceAtOrder(), oi.getPriceAtOrder().multiply(BigDecimal.valueOf(oi.getQuantity())));
    }
}
