package com.orderflow.model;

import static com.orderflow.model.DeliveryStatus.CANCELLED;
import static com.orderflow.model.DeliveryStatus.DELIVERED;
import static com.orderflow.model.DeliveryStatus.PENDING;
import static com.orderflow.model.DeliveryStatus.SHIPPED;
import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class DeliveryStatusTest {

    @Test
    void pendingCanShipDeliverOrCancel() {
        assertThat(PENDING.canTransitionTo(SHIPPED)).isTrue();
        assertThat(PENDING.canTransitionTo(DELIVERED)).isTrue();
        assertThat(PENDING.canTransitionTo(CANCELLED)).isTrue();
    }

    @Test
    void shippedCanOnlyBeDelivered() {
        assertThat(SHIPPED.canTransitionTo(DELIVERED)).isTrue();
        assertThat(SHIPPED.canTransitionTo(CANCELLED)).isFalse();
        assertThat(SHIPPED.canTransitionTo(PENDING)).isFalse();
    }

    @Test
    void deliveredAndCancelledAreTerminal() {
        for (DeliveryStatus next : DeliveryStatus.values()) {
            assertThat(DELIVERED.canTransitionTo(next)).isFalse();
            assertThat(CANCELLED.canTransitionTo(next)).isFalse();
        }
    }
}
