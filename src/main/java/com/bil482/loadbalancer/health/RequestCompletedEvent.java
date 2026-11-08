package com.bil482.loadbalancer.health;

import com.bil482.loadbalancer.core.Outcome;
import java.util.Objects;

/**
 * Published by the load balancer when a request it routed has its final response.
 * The adaptive strategy uses it for its latency estimates (SRS UC-02 step 3, §5.5.1).
 * Observer notification; see {@link EventBus}.
 *
 * <p>The backend id follows the rule of {@code Response.servedBy()}: it is required for
 * {@link Outcome#SUCCESS} and may be {@code null} when no backend served the request,
 * for example {@link Outcome#REJECTED_NO_BACKEND}.
 *
 * @param time      simulation time at which the request completed
 * @param backendId id of the backend that handled the request, or {@code null} if none did
 * @param latency   seconds from the original arrival to completion, including queueing
 * @param outcome   final result of the request
 */
public record RequestCompletedEvent(double time, String backendId, double latency, Outcome outcome)
        implements SystemEvent {

    /**
     * Validates the fields; invalid values are programming errors and fail fast.
     *
     * @throws IllegalArgumentException if {@code time} or {@code latency} is negative or not a
     *                                  number, or {@code backendId} is blank
     * @throws NullPointerException     if {@code outcome} is {@code null}, or {@code backendId}
     *                                  is {@code null} for a successful request
     */
    public RequestCompletedEvent {
        if (!(time >= 0)) {
            throw new IllegalArgumentException("time must be >= 0, was " + time);
        }
        if (!(latency >= 0)) {
            throw new IllegalArgumentException("latency must be >= 0, was " + latency);
        }
        Objects.requireNonNull(outcome, "outcome");
        if (outcome == Outcome.SUCCESS) {
            Objects.requireNonNull(backendId, "backendId is required for SUCCESS");
        }
        if (backendId != null && backendId.isBlank()) {
            throw new IllegalArgumentException("backendId must not be blank when supplied");
        }
    }
}
