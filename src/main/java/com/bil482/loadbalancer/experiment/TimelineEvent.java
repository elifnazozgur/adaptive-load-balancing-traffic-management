package com.bil482.loadbalancer.experiment;

import java.util.Objects;

/**
 * One fault-injection step of a scenario timeline (SRS §5.5.2, UC-05). The scenario runner
 * turns each step into the matching fail-server, recover-server or degrade-server command
 * scheduled at {@code time}.
 *
 * <p>Design decision: the timeline is plain data, so scenarios do not depend on the command
 * classes and can be compared and printed.
 *
 * @param time           simulation time in seconds, finite and &gt;= 0
 * @param action         what happens to the backend
 * @param backendId      identifier of the target backend
 * @param slowdownFactor slowdown factor for {@link Action#DEGRADE}, 1.0 otherwise
 */
public record TimelineEvent(double time, Action action, String backendId, double slowdownFactor) {

    /** The three UC-05 fault-injection commands. */
    public enum Action { FAIL, RECOVER, DEGRADE }

    /**
     * @throws NullPointerException     if {@code action} or {@code backendId} is {@code null}
     * @throws IllegalArgumentException if the time is negative or not finite, the id is
     *                                  blank, or the factor does not fit the action
     */
    public TimelineEvent {
        if (!Double.isFinite(time) || time < 0) {
            throw new IllegalArgumentException("time must be finite and >= 0, was " + time);
        }
        Objects.requireNonNull(action, "action");
        if (Objects.requireNonNull(backendId, "backendId").isBlank()) {
            throw new IllegalArgumentException("backendId must not be blank");
        }
        if (action == Action.DEGRADE ? !(Double.isFinite(slowdownFactor) && slowdownFactor > 1.0)
                : slowdownFactor != 1.0) {
            throw new IllegalArgumentException("slowdownFactor must be > 1.0 for DEGRADE and 1.0 otherwise, was "
                    + slowdownFactor);
        }
    }

    /** Crashes {@code backendId} at {@code time}. */
    public static TimelineEvent fail(double time, String backendId) {
        return new TimelineEvent(time, Action.FAIL, backendId, 1.0);
    }

    /** Restarts {@code backendId} at {@code time}. */
    public static TimelineEvent recover(double time, String backendId) {
        return new TimelineEvent(time, Action.RECOVER, backendId, 1.0);
    }

    /** Slows {@code backendId} down by {@code factor} at {@code time}. */
    public static TimelineEvent degrade(double time, String backendId, double factor) {
        return new TimelineEvent(time, Action.DEGRADE, backendId, factor);
    }
}
