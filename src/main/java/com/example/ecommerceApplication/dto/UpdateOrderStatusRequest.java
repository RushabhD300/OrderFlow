package com.example.ecommerceApplication.dto;

import com.example.ecommerceApplication.model.DeliveryStatus;

import jakarta.validation.constraints.NotNull;

public record UpdateOrderStatusRequest(@NotNull DeliveryStatus status) {
}
