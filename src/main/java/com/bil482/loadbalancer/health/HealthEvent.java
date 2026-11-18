package com.bil482.loadbalancer.health;

import com.bil482.loadbalancer.server.state.HealthStatus;
import java.util.Objects;

/**
 * Published by a health monitor when the observed health of a backend changes
 * (SRS UC-03 step 4, 2a, 2c; UC-03.1 R2). Observer notification; see {@link EventBus}.
 *
 * <p>Design decisions:
 * <ul>
 *   <li>The backend is carried by its identifier, not as an object, so the event stays a
 *       plain value. The subscribers (load balancer, fault-tolerance manager, metrics)
 *       need only the identifier.</li>
 *   <li>Every event is one transition of SRS Figure 5.2 (AT-10), and every transition is
 *       published exactly once (UC-03 postcondition). One probe can publish two events at
 *       the same time, RECOVERING → HEALTHY and HEALTHY → DEGRADED, when a server is slow
 *       at the end of its slow-start window.</li>
 * </ul>
 *
 * @param backend the identifier of the backend, for example {@code "S2"}
 * @param from    the observed health before the transition
 * @param to      the observed health after the transition
 * @param time    simulation time of the transition
 */
public record HealthEvent(String backend, HealthStatus from, HealthStatus to, double time)
        implements SystemEvent {

    /**
     * Validates the fields; invalid values are programming errors and fail fast.
     *
     * @throws IllegalArgumentException if {@code time} is negative or not a number, the
     *                                  identifier is blank, or {@code from} equals
     *                                  {@code to} (no transition)
     * @throws NullPointerException     if the identifier or a status is {@code null}
     */
    public HealthEvent {
        Objects.requireNonNull(backend, "backend");
        if (backend.isBlank()) {
            throw new IllegalArgumentException("backend must not be blank");
        }
        Objects.requireNonNull(from, "from");
        Objects.requireNonNull(to, "to");
        if (from == to) {
            throw new IllegalArgumentException("a health event needs a change, was " + from + " -> " + to);
        }
        if (!(time >= 0)) {
            throw new IllegalArgumentException("time must be >= 0, was " + time);
        }
    }
}