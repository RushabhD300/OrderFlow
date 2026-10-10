package com.example.ecommerce.dto.request;

import java.time.LocalDate;

import com.example.ecommerce.model.DeliveryStatus;
import com.example.ecommerce.model.PaymentStatus;

/** Optional admin order-search criteria; null fields are ignored. */
public record OrderFilter(DeliveryStatus status, PaymentStatus paymentStatus, String customer,
        LocalDate from, LocalDate to) {

    public static OrderFilter none() {
        return new OrderFilter(null, null, null, null, null);
    }
}
