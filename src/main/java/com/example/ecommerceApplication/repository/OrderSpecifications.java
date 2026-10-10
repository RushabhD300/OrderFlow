package com.example.ecommerceApplication.repository;

import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

import org.springframework.data.jpa.domain.Specification;

import com.example.ecommerceApplication.dto.OrderFilter;
import com.example.ecommerceApplication.model.Order;

import jakarta.persistence.criteria.Predicate;

/** Builds the admin order search from whichever filters were supplied. */
public final class OrderSpecifications {

    private OrderSpecifications() {
    }

    public static Specification<Order> matching(OrderFilter filter) {
        return (order, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();

            if (filter.status() != null) {
                predicates.add(cb.equal(order.get("deliveryStatus"), filter.status()));
            }
            if (filter.paymentStatus() != null) {
                predicates.add(cb.equal(order.get("paymentStatus"), filter.paymentStatus()));
            }
            if (filter.customer() != null && !filter.customer().isBlank()) {
                String pattern = "%" + filter.customer().trim().toLowerCase() + "%";
                predicates.add(cb.like(cb.lower(order.get("customer").get("userName")), pattern));
            }
            if (filter.from() != null) {
                predicates.add(cb.greaterThanOrEqualTo(order.get("orderDate"), filter.from().atStartOfDay()));
            }
            if (filter.to() != null) {
                predicates.add(cb.lessThanOrEqualTo(order.get("orderDate"), filter.to().atTime(LocalTime.MAX)));
            }

            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }
}
