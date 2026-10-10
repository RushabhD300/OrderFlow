package com.example.ecommerceApplication.dto;

import java.math.BigDecimal;

import com.example.ecommerceApplication.model.Product;
import com.example.ecommerceApplication.model.ProductType;

public record ProductResponse(Long id, String name, String description, ProductType type,
        Integer quantity, BigDecimal price, String brandName) {

    public static ProductResponse from(Product p) {
        return new ProductResponse(p.getId(), p.getName(), p.getDescription(), p.getType(),
                p.getQuantity(), p.getPrice(), p.getBrandName());
    }
}
