package com.example.ecommerce.dto.response;

import java.math.BigDecimal;

import com.example.ecommerce.model.Product;
import com.example.ecommerce.model.ProductType;

public record ProductResponse(Long id, String name, String description, ProductType type,
        Integer quantity, BigDecimal price, String brandName) {

    public static ProductResponse from(Product p) {
        return new ProductResponse(p.getId(), p.getName(), p.getDescription(), p.getType(),
                p.getQuantity(), p.getPrice(), p.getBrandName());
    }
}
