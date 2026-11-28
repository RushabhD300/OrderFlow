package com.orderflow.repository;

import java.util.ArrayList;
import java.util.List;

import org.springframework.data.jpa.domain.Specification;

import com.orderflow.model.Product;
import com.orderflow.model.ProductType;

import jakarta.persistence.criteria.Predicate;

/** Builds the public catalog search: active products only, plus whichever filters were supplied. */
public final class ProductSpecifications {

    private ProductSpecifications() {
    }

    /**
     * @param text matched case-insensitively against name, brand and description; blank means any
     * @param type exact product type; null means any
     */
    public static Specification<Product> activeMatching(String text, ProductType type) {
        return (product, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.isTrue(product.get("active")));

            if (type != null) {
                predicates.add(cb.equal(product.get("type"), type));
            }
            if (text != null && !text.isBlank()) {
                String pattern = "%" + escapeLike(text.trim().toLowerCase()) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(product.get("name")), pattern, '\\'),
                        cb.like(cb.lower(product.get("brandName")), pattern, '\\'),
                        cb.like(cb.lower(product.get("description")), pattern, '\\')));
            }

            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }

    // A search for "100%" should match the literal text, not act as a wildcard
    private static String escapeLike(String text) {
        return text.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
