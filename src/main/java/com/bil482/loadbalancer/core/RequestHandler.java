package com.bil482.loadbalancer.core;

/**
 * Common request boundary for the load balancer and backends (SAO §8.4, ADR-03).
 * Callers depend on this contract rather than a concrete routing or server class.
 */
@FunctionalInterface
public interface RequestHandler {

    /**
     * Accepts a request and invokes the callback exactly once with its final response.
     * Completion may occur immediately for a rejection or at a later simulated event.
     * Normal failures are {@link Outcome} values, not exceptions (ADR-08).
     *
     * @param request non-null, valid request
     * @param callback non-null completion callback
     */
    void handle(Request request, ResponseCallback callback);
}
