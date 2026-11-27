package com.orderflow.dto.request;

import com.orderflow.model.DeliveryStatus;

import jakarta.validation.constraints.NotNull;

public record UpdateOrderStatusRequest(@NotNull DeliveryStatus status) {
}
