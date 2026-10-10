package com.example.ecommerceApplication.dto;

import java.math.BigDecimal;
import java.util.List;

import com.example.ecommerceApplication.model.Cart;
import com.example.ecommerceApplication.model.CartItems;

public record CartResponse(List<Item> items, BigDecimal total) {

    public record Item(Long id, Long productId, String productName, BigDecimal unitPrice,
            Integer quantity, Integer availableStock, BigDecimal subtotal) {
    }

    public static CartResponse from(Cart cart, BigDecimal total) {
        List<Item> items = cart.getItems().stream().map(CartResponse::item).toList();
        return new CartResponse(items, total);
    }

    private static Item item(CartItems ci) {
        var p = ci.getProduct();
        return new Item(ci.getId(), p.getId(), p.getName(), p.getPrice(), ci.getQuantity(),
                p.getQuantity(), p.getPrice().multiply(BigDecimal.valueOf(ci.getQuantity())));
    }
}
