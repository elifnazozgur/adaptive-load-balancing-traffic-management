package com.bil482.loadbalancer.resilience;

/**
 * Circuit-breaker states of SRS Figure 5.3, exposed to routing (SRS UC-01 step 2).
 * The load balancer skips a backend whose circuit is {@link #OPEN}.
 */
public enum CircuitStatus {
    /** Requests pass; consecutive failures are counted. */
    CLOSED,
    /** Requests are rejected without reaching the backend until the cool-down ends. */
    OPEN,
    /** One trial request may pass; its result closes or reopens the circuit. */
    HALF_OPEN
}
