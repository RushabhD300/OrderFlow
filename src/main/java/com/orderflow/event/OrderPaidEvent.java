package com.orderflow.event;

/** Published inside the transaction that marks an order PAID; listeners see it only after that commits. */
public record OrderPaidEvent(Long orderId) {
}
