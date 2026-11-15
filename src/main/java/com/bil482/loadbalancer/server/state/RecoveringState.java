package com.bil482.loadbalancer.server.state;

/**
 * Pattern: State (ConcreteState). Intent: represent the slow-start observation window.
 * Motivation: UC-03.1 requires a confirming probe before normal service resumes.
 * Improvement: retains recovery entry time independently for each backend.
 * Metric: HEALTHY is reached only by a successful probe at least 10 simulated seconds later.
 */
public record RecoveringState(double startedAt) implements ServerState {
    public static final double WINDOW_SECONDS = 10;
    public static final double INITIAL_ADMISSION = 0.1;

    public RecoveringState {
        ServerState.requireTime(startedAt);
    }

    @Override
    public HealthStatus status() {
        return HealthStatus.RECOVERING;
    }

    @Override
    public double admissionFactor(double time) {
        requireRecoveryTime(time);
        // The continuous admission ramp is introduced by #82.
        return INITIAL_ADMISSION;
    }

    @Override
    public ServerState onProbeSuccess(double time) {
        requireRecoveryTime(time);
        // UC-03.1 R4: elapsed time alone does not change observed health.
        return time - startedAt >= WINDOW_SECONDS ? new HealthyState() : this;
    }

    @Override
    public ServerState onProbeFailure(double time) {
        requireRecoveryTime(time);
        return ServerState.super.onProbeFailure(time);
    }

    @Override
    public ServerState onDegradationSignal(double slowdown, double time) {
        requireRecoveryTime(time);
        return ServerState.super.onDegradationSignal(slowdown, time);
    }

    private void requireRecoveryTime(double time) {
        ServerState.requireTime(time);
        if (time < startedAt) {
            throw new IllegalArgumentException("time must not precede recovery start");
        }
    }
}
