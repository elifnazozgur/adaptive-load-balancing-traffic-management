package com.bil482.loadbalancer.core;

import java.util.Objects;

/**
 * Final result of a request (SAO Figure 8.1, SRS PF-1).
 *
 * @param request the request, retaining its original arrival time on retries
 * @param outcome exactly one final result
 * @param servedBy backend identifier; may be null for an unserved failure
 * @param completionTime final completion time in simulation seconds
 */
public record Response(Request request, Outcome outcome, String servedBy, double completionTime) {

    public Response {
        Objects.requireNonNull(request, "request");
        Objects.requireNonNull(outcome, "outcome");
        if (!Double.isFinite(completionTime) || completionTime < request.arrivalTime()) {
            throw new IllegalArgumentException(
                    "completionTime must be finite and >= arrivalTime, was " + completionTime);
        }
        if (outcome == Outcome.SUCCESS) {
            Objects.requireNonNull(servedBy, "servedBy is required for SUCCESS");
        }
        if (servedBy != null && servedBy.isBlank()) {
            throw new IllegalArgumentException("servedBy must not be blank when supplied");
        }
    }

    /** Returns total latency in seconds, including queueing and previous attempts. */
    public double latency() {
        return completionTime - request.arrivalTime();
    }
}
