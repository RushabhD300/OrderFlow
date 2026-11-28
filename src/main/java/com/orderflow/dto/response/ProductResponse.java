package com.orderflow.dto.response;

import java.math.BigDecimal;

import com.orderflow.model.Product;
import com.orderflow.model.ProductType;

public record ProductResponse(Long id, String name, String description, ProductType type,
        Integer quantity, BigDecimal price, String brandName) {

    public static ProductResponse from(Product p) {
        return new ProductResponse(p.getId(), p.getName(), p.getDescription(), p.getType(),
                p.getQuantity(), p.getPrice(), p.getBrandName());
    }
}
