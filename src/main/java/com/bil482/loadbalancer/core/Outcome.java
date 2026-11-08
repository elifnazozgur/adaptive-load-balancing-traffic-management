package com.bil482.loadbalancer.core;

/**
 * Request results from SAO Figure 8.1 and SRS UC-01 alternatives.
 * Normal request failures are values rather than exceptions (ADR-08).
 */
public enum Outcome {
    SUCCESS,
    FAILED,
    TIMEOUT,
    REJECTED_NO_BACKEND,
    REJECTED_CIRCUIT_OPEN,
    REJECTED_QUEUE_FULL
}
