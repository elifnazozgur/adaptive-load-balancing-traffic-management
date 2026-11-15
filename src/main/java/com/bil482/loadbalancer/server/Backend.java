package com.bil482.loadbalancer.server;

import com.bil482.loadbalancer.core.RequestHandler;
import com.bil482.loadbalancer.server.state.HealthStatus;

/**
 * Backend request boundary and read-only routing view (SDD §6.3, SAO Figure 8.1).
 * Strategies inspect properties; the load balancer forwards requests through the
 * inherited {@link RequestHandler} contract (ADR-03).
 *
 * <p><b>Design pattern: Proxy</b> (role: Subject).
 * <ul>
 *   <li><b>Intent:</b> give a real server and its later protection proxy the same
 *       request interface.</li>
 *   <li><b>Motivation:</b> fault tolerance must be introduced without coupling routing
 *       callers to a concrete server (ADR-03, SAO Figure 8.1).</li>
 *   <li><b>Improvement:</b> the load balancer and the strategies depend only on this
 *       interface, so a proxy can wrap a server later.</li>
 *   <li><b>Metric:</b> adding the circuit-breaker proxy (UC-03, after PA2) needs 0 changes
 *       in request callers.</li>
 * </ul>
 */
public interface Backend extends RequestHandler {

    /** Returns the unique, nonblank backend identifier. */
    String id();

    /** Returns the positive routing weight used by weighted strategies. */
    int weight();

    /** Returns the nominal service rate in requests per simulation second. */
    int capacity();

    /** Returns the number of requests in service or waiting in this backend's queue. */
    int activeConnections();

    /** Returns the last health status established by monitoring (SRS Figure 5.2). */
    HealthStatus status();

    /** Whether observed health permits this backend to receive traffic. */
    boolean acceptsTraffic();

    /** Observed traffic admission fraction in [0, 1]. */
    double admissionFactor();
}
