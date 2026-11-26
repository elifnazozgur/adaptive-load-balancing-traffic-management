package com.bil482.loadbalancer.resilience;

import java.util.Objects;

/**
 * CLOSED: every request passes and consecutive counted failures are counted
 * (SRS UC-01 5b, Figure 5.3). The threshold-th consecutive failure opens the circuit.
 *
 * <p>Design pattern: State (ConcreteState role); see {@link CircuitBreakerProxy}.
 *
 * <p>The counter lives in this instance, so the instance stays the same while the circuit
 * is closed. Requests admitted earlier in this CLOSED period therefore still count when
 * they complete (see {@link CircuitBreakerProxy} on late outcomes).
 */
final class ClosedState implements CircuitState {
    private final CircuitBreakerConfig config;
    private int consecutiveFailures;

    ClosedState(CircuitBreakerConfig config) {
        this.config = Objects.requireNonNull(config, "config");
    }

    @Override
    public CircuitStatus status() {
        return CircuitStatus.CLOSED;
    }

    @Override
    public boolean allowsRequest(double now) {
        return true;
    }

    @Override
    public CircuitState onSuccess(double now) {
        // Only consecutive failures open the circuit, so a success restarts the count.
        consecutiveFailures = 0;
        return this;
    }

    @Override
    public CircuitState onFailure(double now) {
        consecutiveFailures++;
        if (consecutiveFailures >= config.failureThreshold()) {
            return new OpenState(config, now);
        }
        return this;
    }

    /** Returns the current number of consecutive counted failures. */
    int consecutiveFailures() {
        return consecutiveFailures;
    }
}
