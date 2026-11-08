package com.bil482.loadbalancer.health;

import java.util.Objects;

/**
 * Published by the load balancer when its active strategy is replaced (SRS UC-02 step 5).
 * Observer notification; see {@link EventBus}.
 *
 * <p>The strategies are carried by name, for example {@code "ROUND_ROBIN"}, taken from
 * {@code StrategyType.name()}. Carrying the strategy objects would make this package
 * depend on {@code balancer}, which already depends on this package, and would create
 * a package cycle (ADR-09).
 *
 * @param time             simulation time of the switch
 * @param previousStrategy name of the strategy that was replaced
 * @param newStrategy      name of the strategy that is now active; equal to
 *                         {@code previousStrategy} when the same strategy is selected
 *                         again (UC-02 alternative flow 3a)
 */
public record StrategyChangedEvent(double time, String previousStrategy, String newStrategy)
        implements SystemEvent {

    /**
     * Validates the fields; invalid values are programming errors and fail fast.
     *
     * @throws IllegalArgumentException if {@code time} is negative or not a number
     * @throws NullPointerException     if a strategy name is {@code null}
     */
    public StrategyChangedEvent {
        if (!(time >= 0)) {
            throw new IllegalArgumentException("time must be >= 0, was " + time);
        }
        Objects.requireNonNull(previousStrategy, "previousStrategy");
        Objects.requireNonNull(newStrategy, "newStrategy");
    }
}
