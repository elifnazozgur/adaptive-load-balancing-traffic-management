package com.bil482.loadbalancer.balancer.strategy;

import com.bil482.loadbalancer.core.Request;
import com.bil482.loadbalancer.server.Backend;
import java.util.List;
import java.util.Optional;

/**
 * Pattern: Strategy (temporary AT-18 ConcreteStrategy).
 * Intent: supply another selection algorithm through the existing interface.
 * Motivation: measure NFR-M1 without special cases in the load balancer or CLI.
 * Improvement: the Factory Method registration makes it selectable end to end.
 * Metric: exactly two production files (this class and StrategyType) change.
 */
public final class DummyStrategy implements LoadBalancingStrategy {
    @Override public Optional<Backend> select(Request request, List<Backend> candidates) {
        return candidates.stream().findFirst();
    }

    @Override public String name() { return "DUMMY"; }
}
