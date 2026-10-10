package com.example.ecommerceApplication.model;

public enum DeliveryStatus {
    PENDING, SHIPPED, DELIVERED, CANCELLED;

    /** Allowed lifecycle moves; DELIVERED and CANCELLED are terminal. */
    public boolean canTransitionTo(DeliveryStatus next) {
        return switch (this) {
            case PENDING -> next == SHIPPED || next == DELIVERED || next == CANCELLED;
            case SHIPPED -> next == DELIVERED;
            case DELIVERED, CANCELLED -> false;
        };
    }
}
