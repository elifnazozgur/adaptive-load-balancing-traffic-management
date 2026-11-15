package com.bil482.loadbalancer.server.state;

/**
 * Pattern: State (ConcreteState). Intent: represent an observed slowdown.
 * Motivation: UC-03 2a halves admission. Improvement: isolates degraded admission and recovery rules.
 * Metric: normal-speed and refused probes each follow one tested Figure 5.2 edge; see ServerState.
 */
public record DegradedState() implements ServerState {
    @Override
    public HealthStatus status() {
        return HealthStatus.DEGRADED;
    }

    @Override
    public double admissionFactor(double time) {
        ServerState.requireTime(time);
        return 0.5;
    }

    @Override
    public ServerState onProbeSuccess(double time) {
        ServerState.requireTime(time);
        // UC-03 alternative 2c: a normal-speed probe restores HEALTHY.
        return new HealthyState();
    }

    @Override
    public ServerState onDegradationSignal(double slowdown, double time) {
        ServerState.super.onDegradationSignal(slowdown, time);
        return slowdown == 1 ? new HealthyState() : this;
    }
}
