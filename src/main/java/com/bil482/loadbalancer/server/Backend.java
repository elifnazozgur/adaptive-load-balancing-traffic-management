package com.bil482.loadbalancer.server;

import com.bil482.loadbalancer.core.RequestHandler;

/**
 * Backend request boundary and read-only routing view (SDD §6.3, SAO Figure 8.1).
 * Strategies inspect properties; the load balancer forwards requests through the
 * inherited {@link RequestHandler} contract (ADR-03).
 *
 * <p><b>Design pattern: Proxy (Subject role).</b> Its intent is to give a real server
 * and its later protection proxy the same request interface. Fault tolerance must
 * be introduced without coupling routing callers to a concrete server. Keeping
 * this boundary stable lets a proxy wrap a server with zero request-caller changes
 * (ADR-03 and SAO Figure 8.1). The circuit-breaker proxy is a later use case.</p>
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
}
