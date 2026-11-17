package com.bil482.loadbalancer.health;

/**
 * Detects changes in the observed health of the backends and publishes them as
 * {@link HealthEvent}s (SRS UC-03; Architecture C4, ADR-06).
 *
 * <p>The polling monitor (#80) and the heartbeat monitor (#81) implement this interface,
 * so a run selects one with {@code --monitor} and the rest of the system does not change.
 *
 * <p><b>Design pattern: Observer</b> (an implementation publishes the notifications that
 * the {@link EventBus} delivers); see {@link EventBus} for the pattern description.
 *
 * <p>Design decision: the simulation scheduler cannot cancel a scheduled action, so
 * {@link #stop()} only marks the monitor stopped; an already scheduled check then does
 * nothing and schedules no further check.
 */
public interface HealthMonitor {

    /**
     * Schedules the periodic health checks; the first check runs one interval after the
     * current simulation time (UC-03 step 1).
     *
     * @throws IllegalStateException if the monitor was already started
     */
    void start();

    /** Stops the periodic checks; no event is published after this call. */
    void stop();

    /**
     * Returns the monitoring messages exchanged so far, the {@code monitoring_msgs} column
     * of SRS §5.5.4: probes and replies (polling) or heartbeats (heartbeat).
     *
     * @return the number of messages, never negative
     */
    long messagesExchanged();
}