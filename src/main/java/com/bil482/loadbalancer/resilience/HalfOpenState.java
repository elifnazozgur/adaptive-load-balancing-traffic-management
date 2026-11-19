package com.bil482.loadbalancer.resilience;

import java.util.Objects;

/**
 * HALF_OPEN: exactly one trial request may pass (SRS UC-01 4a, Figure 5.3). A counted success
 * closes the circuit; a counted failure opens it again with a new cool-down.
 *
 * <p>Design pattern: State (ConcreteState role); see {@link CircuitBreakerProxy}.
 *
 * <p>Design decision: while the trial is in flight, further requests are rejected as if
 * the circuit were OPEN, so a backend that is still failing receives one request, not a
 * burst. If the trial ends with a neutral outcome (full queue), the trial gave no answer,
 * so a fresh permit is issued instead of leaving the circuit waiting forever.
 */
final class HalfOpenState implements CircuitState {
    private final CircuitBreakerConfig config;
    private boolean trialInFlight;

    HalfOpenState(CircuitBreakerConfig config) {
        this.config = Objects.requireNonNull(config, "config");
    }

    @Override
    public CircuitStatus status() {
        return CircuitStatus.HALF_OPEN;
    }

    @Override
    public boolean allowsRequest(double now) {
        if (trialInFlight) {
            return false;
        }
        trialInFlight = true;
        return true;
    }

    @Override
    public boolean admitsTraffic() {
        return !trialInFlight;
    }

    @Override
    public CircuitState onSuccess(double now) {
        return new ClosedState(config);
    }

    @Override
    public CircuitState onFailure(double now) {
        return new OpenState(config, now);
    }

    @Override
    public CircuitState onNeutral(double now) {
        return new HalfOpenState(config);
    }
}
