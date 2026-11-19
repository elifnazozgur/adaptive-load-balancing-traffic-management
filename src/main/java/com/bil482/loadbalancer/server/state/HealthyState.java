package com.bil482.loadbalancer.server.state;

/**
 * Pattern: State (ConcreteState). Intent: represent normal observed service (UC-03).
 * Motivation: healthy probes preserve full admission. Improvement: owns healthy transition rules.
 * Metric: slowdown and refusal each follow one tested Figure 5.2 edge; see ServerState.
 */
public record HealthyState() implements ServerState {
    @Override
    public HealthStatus status() {
        return HealthStatus.HEALTHY;
    }

    @Override
    public double admissionFactor(double time) {
        ServerState.requireTime(time);
        return 1;
    }

    @Override
    public ServerState onProbeSuccess(double time) {
        ServerState.requireTime(time);
        return this;
    }

    @Override
    public ServerState onDegradationSignal(double slowdown, double time) {
        ServerState.super.onDegradationSignal(slowdown, time);
        // UC-03 alternative 2a: measured slowdown reduces observed admission.
        return slowdown > 1 ? new DegradedState() : this;
    }
}
