package com.bil482.loadbalancer.balancer.strategy;

import com.bil482.loadbalancer.health.EventBus;
import java.util.Objects;
import java.util.random.RandomGenerator;

/**
 * The collaborators a strategy may need when {@link StrategyType} creates it.
 * Every strategy is created with the same object, so wiring is done in one place.
 *
 * @param routingStream seeded random stream for routing decisions (SRS PF-6), used by
 *                      the random strategy
 * @param bus           event bus to which the adaptive strategy subscribes
 *                      (UC-02 step 3)
 */
public record StrategyDependencies(RandomGenerator routingStream, EventBus bus) {

    /**
     * @throws NullPointerException if a collaborator is {@code null}
     */
    public StrategyDependencies {
        Objects.requireNonNull(routingStream, "routingStream");
        Objects.requireNonNull(bus, "bus");
    }
}
