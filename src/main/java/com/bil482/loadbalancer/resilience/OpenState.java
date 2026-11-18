package com.bil482.loadbalancer.resilience;

import java.util.Objects;

/**
 * OPEN: requests are rejected without reaching the backend (SRS UC-01 4a, Figure 5.3).
 *
 * <p>Design pattern: State (ConcreteState role); see {@link CircuitBreakerProxy}.
 *
 * <p>Design decision: outcomes of requests admitted before the circuit opened are ignored
 * here; the backend already failed often enough, and a late success must not close the
 * circuit without a trial.
 */
final class OpenState implements CircuitState {
    private final CircuitBreakerConfig config;
    private final double openedAt;

    OpenState(CircuitBreakerConfig config, double openedAt) {
        this.config = Objects.requireNonNull(config, "config");
        this.openedAt = openedAt;
    }

    @Override
    public CircuitStatus status() {
        return CircuitStatus.OPEN;
    }

    /** After the cool-down, the circuit lets one trial request through (Figure 5.3). */
    @Override
    public CircuitState refresh(double now) {
        if (now >= openedAt + config.coolDown()) {
            return new HalfOpenState(config);
        }
        return this;
    }

    @Override
    public boolean allowsRequest(double now) {
        return false;
    }

    @Override
    public boolean admitsTraffic() {
        return false;
    }

    @Override
    public CircuitState onSuccess(double now) {
        return this;
    }

    @Override
    public CircuitState onFailure(double now) {
        return this;
    }

    /** Returns the simulation time at which the circuit opened. */
    double openedAt() {
        return openedAt;
    }
}
