package com.bil482.loadbalancer.core;

import java.util.Objects;

/**
 * An immutable client request (SAO Figure 8.1, SRS UC-01).
 *
 * @param id unique request identifier
 * @param arrivalTime original arrival time in simulation seconds, including on retries
 * @param attempt attempt number, starting at one
 * @param cost positive amount of work used by the service-time model (SRS CO-7)
 */
public record Request(String id, double arrivalTime, int attempt, double cost) {

    public Request {
        Objects.requireNonNull(id, "id");
        if (id.isBlank()) {
            throw new IllegalArgumentException("id must not be blank");
        }
        if (!Double.isFinite(arrivalTime) || arrivalTime < 0) {
            throw new IllegalArgumentException("arrivalTime must be finite and >= 0, was " + arrivalTime);
        }
        if (attempt < 1) {
            throw new IllegalArgumentException("attempt must be >= 1, was " + attempt);
        }
        if (!Double.isFinite(cost) || cost <= 0) {
            throw new IllegalArgumentException("cost must be finite and > 0, was " + cost);
        }
    }

    /**
     * Preserves the original arrival time so latency includes all attempts (UC-01 6a).
     *
     * @throws ArithmeticException if the attempt counter would overflow
     */
    public Request nextAttempt() {
        return new Request(id, arrivalTime, Math.incrementExact(attempt), cost);
    }
}
