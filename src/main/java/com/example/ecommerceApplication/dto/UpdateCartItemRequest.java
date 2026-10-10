package com.example.ecommerceApplication.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

/** A quantity of 0 removes the item. */
public record UpdateCartItemRequest(@NotNull @PositiveOrZero Integer quantity) {
}
