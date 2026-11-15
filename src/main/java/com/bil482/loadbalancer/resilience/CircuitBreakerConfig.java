package com.bil482.loadbalancer.resilience;

/**
 * Circuit-breaker parameters (SRS §5.5.1).
 *
 * @param failureThreshold consecutive counted failures that open the circuit
 * @param coolDown simulation seconds the circuit stays OPEN before a trial request
 */
public record CircuitBreakerConfig(int failureThreshold, double coolDown) {

    /** SRS §5.5.1 values: 5 consecutive failures, 2 s cool-down. */
    public static final CircuitBreakerConfig DEFAULT = new CircuitBreakerConfig(5, 2.0);

    public CircuitBreakerConfig {
        if (failureThreshold < 1) {
            throw new IllegalArgumentException("failureThreshold must be >= 1, was " + failureThreshold);
        }
        if (!Double.isFinite(coolDown) || coolDown < 0) {
            throw new IllegalArgumentException("coolDown must be finite and >= 0, was " + coolDown);
        }
    }
}
