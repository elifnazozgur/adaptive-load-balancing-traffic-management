package com.bil482.loadbalancer.balancer.strategy;

import com.bil482.loadbalancer.core.Request;
import com.bil482.loadbalancer.core.ResponseCallback;
import com.bil482.loadbalancer.server.Backend;
import com.bil482.loadbalancer.server.state.HealthStatus;

/** Fixed backend for strategy tests. Strategies only read its properties. */
record TestBackend(String id, int weight, int capacity, int activeConnections) implements Backend {

    static TestBackend of(String id) {
        return new TestBackend(id, 1, 1, 0);
    }

    @Override
    public HealthStatus status() {
        return HealthStatus.HEALTHY;
    }

    @Override
    public boolean acceptsTraffic() {
        return true;
    }

    @Override
    public double admissionFactor() {
        return 1;
    }

    @Override
    public void handle(Request request, ResponseCallback callback) {
        throw new UnsupportedOperationException("strategy tests do not send requests");
    }
}
