package com.bil482.loadbalancer.resilience;

/**
 * One state of a backend's circuit breaker (SRS UC-01 4a, 5b; Figure 5.3; Architecture C5).
 *
 * <p><b>Design pattern: State</b> (role: State). {@link CircuitBreakerProxy} is the
 * Context; {@link ClosedState}, {@link OpenState} and {@link HalfOpenState} are the
 * concrete states. See {@link CircuitBreakerProxy} for intent, motivation, improvement
 * and metric.
 *
 * <p>Design decision: every event method returns the next state instead of changing the
 * proxy, the same shape as the server health states (issue #75). The proxy only stores
 * the returned state, so all transitions of Figure 5.3 are in these classes.
 */
interface CircuitState {

    /** Returns the status this state represents. */
    CircuitStatus status();

    /**
     * Applies a time-driven transition and returns the state valid at {@code now}.
     *
     * <p>Design decision: the cool-down is checked lazily from the clock instead of with a
     * scheduled event. Routing skips OPEN backends, so the transition must not wait for a
     * request to arrive; asking the proxy for its status at a later time is enough.
     */
    default CircuitState refresh(double now) {
        return this;
    }

    /**
     * Decides whether a request may be forwarded at {@code now}. In HALF_OPEN a positive
     * answer uses up the single trial permit.
     */
    boolean allowsRequest(double now);

    /**
     * Whether the load balancer may pick this backend as a candidate (SRS UC-01 step 2).
     * Unlike {@link #allowsRequest(double)} it uses up nothing. OPEN and a HALF_OPEN circuit
     * whose trial is in flight return {@code false}.
     */
    default boolean admitsTraffic() {
        return true;
    }

    /** A counted success (UC-01 step 6); returns the next state. */
    CircuitState onSuccess(double now);

    /** A counted failure (UC-01 5b); returns the next state. */
    CircuitState onFailure(double now);

    /**
     * An outcome that does not count for the breaker, such as a full queue (UC-01 5a);
     * returns the next state.
     */
    default CircuitState onNeutral(double now) {
        return this;
    }
}
