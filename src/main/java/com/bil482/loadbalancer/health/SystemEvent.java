package com.bil482.loadbalancer.health;

/**
 * An event delivered through the {@link EventBus}.
 *
 * <p>The hierarchy is sealed, so the set of event types is closed and checked by the
 * compiler (ADR-05). PA2 contained only the events that UC-02 needs; {@link HealthEvent}
 * is added with UC-03.
 *
 * <p><b>Design pattern: Observer</b> (the notification passed from Subject to Observers);
 * see {@link EventBus} for the pattern description.
 */
public sealed interface SystemEvent permits StrategyChangedEvent, RequestCompletedEvent, HealthEvent {

    /**
     * Simulation time at which the event happened, in seconds of the virtual clock.
     *
     * @return the simulation time, never negative
     */
    double time();
}
