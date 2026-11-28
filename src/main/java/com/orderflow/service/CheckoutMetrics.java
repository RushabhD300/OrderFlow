package com.orderflow.service;

import java.util.function.Function;
import java.util.function.Supplier;

import org.springframework.stereotype.Component;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;

/**
 * Business metrics for checkout, exported at /actuator/prometheus:
 * <ul>
 *   <li>{@code orderflow.checkout} timer, tagged outcome = paid | replayed | declined | out_of_stock | invalid | error.
 *       Its count is the checkout rate per outcome; latency percentiles cover the whole request.</li>
 *   <li>{@code orderflow.payment.gateway} timer, tagged provider and result, for the external call alone.</li>
 *   <li>{@code orderflow.checkout.reservations_released} counter for checkouts the sweeper had to abandon.</li>
 * </ul>
 */
@Component
public class CheckoutMetrics {

    private static final double[] PERCENTILES = { 0.5, 0.95, 0.99 };

    private final MeterRegistry registry;
    private final Counter reservationsReleased;

    public CheckoutMetrics(MeterRegistry registry) {
        this.registry = registry;
        this.reservationsReleased = Counter.builder("orderflow.checkout.reservations_released")
                .description("Stock reservations released because payment never completed")
                .register(registry);
    }

    public Timer.Sample start() {
        return Timer.start(registry);
    }

    public void recordCheckout(Timer.Sample sample, String outcome) {
        sample.stop(Timer.builder("orderflow.checkout")
                .description("Checkout requests by outcome")
                .tag("outcome", outcome)
                .publishPercentiles(PERCENTILES)
                .publishPercentileHistogram()
                .register(registry));
    }

    public <T> T timeGateway(String provider, Supplier<T> call, Function<T, Boolean> succeeded) {
        Timer.Sample sample = Timer.start(registry);
        String result = "error";
        try {
            T value = call.get();
            result = Boolean.TRUE.equals(succeeded.apply(value)) ? "success" : "failure";
            return value;
        } finally {
            sample.stop(Timer.builder("orderflow.payment.gateway")
                    .description("Latency of payment provider calls")
                    .tag("provider", provider)
                    .tag("result", result)
                    .publishPercentiles(PERCENTILES)
                    .publishPercentileHistogram()
                    .register(registry));
        }
    }

    public void reservationsReleased(int count) {
        reservationsReleased.increment(count);
    }
}
