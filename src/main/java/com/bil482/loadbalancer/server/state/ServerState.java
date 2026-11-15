package com.bil482.loadbalancer.server.state;

/**
 * Pattern: State (State role).
 * Intent: delegate observed-health transitions and admission to the current state.
 * Motivation: UC-03 probe outcomes have different meanings during normal service and recovery.
 * Improvement: immutable state objects keep transition rules out of BackendServer and monitors.
 * Metric: each Figure 5.2 transition has one state-level test; fault injection changes zero states.
 *
 * <p>Times are nonnegative finite simulation seconds. Probe success means normal speed;
 * monitors report a measured slowdown separately with onDegradationSignal.
 */
public sealed interface ServerState permits HealthyState, DegradedState, DownState, RecoveringState {
    HealthStatus status();

    double admissionFactor(double time);

    default boolean acceptsTraffic(double time) {
        return admissionFactor(time) > 0;
    }

    ServerState onProbeSuccess(double time);

    default ServerState onProbeFailure(double time) {
        requireTime(time);
        // UC-03 step 3 and UC-03.1 R3a: a refused probe makes any observed state DOWN.
        return status() == HealthStatus.DOWN ? this : new DownState();
    }

    default ServerState onDegradationSignal(double slowdown, double time) {
        requireTime(time);
        if (!Double.isFinite(slowdown) || slowdown < 1) {
            throw new IllegalArgumentException("slowdown must be finite and >= 1");
        }
        return this;
    }

    static void requireTime(double time) {
        if (!Double.isFinite(time) || time < 0) {
            throw new IllegalArgumentException("time must be finite and >= 0");
        }
    }
}
