package com.bil482.loadbalancer.server.state;

/**
 * Pattern: State (ConcreteState). Intent: exclude an observed failed server from admission.
 * Motivation: a successful probe starts controlled recovery. Improvement: owns the DOWN exit rule.
 * Metric: recovery requires one successful probe; repeated failures keep the same state; see ServerState.
 */
public record DownState() implements ServerState {
    @Override
    public HealthStatus status() {
        return HealthStatus.DOWN;
    }

    @Override
    public double admissionFactor(double time) {
        ServerState.requireTime(time);
        return 0;
    }

    @Override
    public ServerState onProbeSuccess(double time) {
        ServerState.requireTime(time);
        // UC-03.1 R1: recovery starts when a probe succeeds, not when restart is injected.
        return new RecoveringState(time);
    }
}
