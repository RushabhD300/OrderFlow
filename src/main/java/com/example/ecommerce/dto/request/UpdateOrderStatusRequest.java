package com.example.ecommerce.dto.request;

import com.example.ecommerce.model.DeliveryStatus;

import jakarta.validation.constraints.NotNull;

public record UpdateOrderStatusRequest(@NotNull DeliveryStatus status) {
}
