package com.bil482.loadbalancer.experiment;

import com.bil482.loadbalancer.balancer.strategy.AdaptiveStrategy;
import com.bil482.loadbalancer.resilience.CircuitBreakerConfig;
import com.bil482.loadbalancer.server.BackendServer;
import com.bil482.loadbalancer.server.state.RecoveringState;

/**
 * Timing and threshold values of SRS §5.5.1 in one place. Values are defaults and can be
 * changed per experiment, for example the probe and heartbeat intervals of the monitoring
 * interval sweep (SRS §5.5.3).
 *
 * <p>Design decision: where a component already defines one of these values as a constant,
 * {@link #DEFAULTS} reads that constant, so the default exists only once in the code.
 *
 * @param probeInterval              seconds between polling probe rounds
 * @param probeTimeout               seconds a polling probe waits for a reply
 * @param heartbeatInterval          seconds between heartbeats of a backend
 * @param heartbeatTimeout           seconds without a heartbeat before a backend is DOWN
 * @param requestTimeout             seconds before a request times out (UC-01 6a)
 * @param queueLimit                 requests a backend can queue
 * @param maxRetries                 additional attempts after the first one
 * @param circuitBreaker             failure threshold and cool-down of every breaker
 * @param slowStartWindow            seconds of the RECOVERING admission ramp (UC-03.1)
 * @param degradedAdmission          admission factor of a DEGRADED backend
 * @param recoveringInitialAdmission admission factor at the start of RECOVERING
 * @param ewmaAlpha                  smoothing factor of the Adaptive strategy
 * @param seedsPerConfiguration      seeds run for every scenario × strategy pair
 */
public record SimulationParameters(
        double probeInterval, double probeTimeout, double heartbeatInterval, double heartbeatTimeout,
        double requestTimeout, int queueLimit, int maxRetries, CircuitBreakerConfig circuitBreaker,
        double slowStartWindow, double degradedAdmission, double recoveringInitialAdmission,
        double ewmaAlpha, int seedsPerConfiguration) {

    /** The defaults of SRS §5.5.1. */
    public static final SimulationParameters DEFAULTS = new SimulationParameters(
            0.5, 0.2, 0.5, 1.5,
            2.0, BackendServer.QUEUE_LIMIT, 2, CircuitBreakerConfig.DEFAULT,
            RecoveringState.WINDOW_SECONDS, 0.5, RecoveringState.INITIAL_ADMISSION,
            AdaptiveStrategy.ALPHA, 5);

    /**
     * @throws NullPointerException     if {@code circuitBreaker} is {@code null}
     * @throws IllegalArgumentException if a time is not positive and finite, a count is
     *                                  out of range or a factor is outside (0, 1]
     */
    public SimulationParameters {
        requirePositive(probeInterval, "probeInterval");
        requirePositive(probeTimeout, "probeTimeout");
        requirePositive(heartbeatInterval, "heartbeatInterval");
        requirePositive(heartbeatTimeout, "heartbeatTimeout");
        requirePositive(requestTimeout, "requestTimeout");
        requirePositive(slowStartWindow, "slowStartWindow");
        if (queueLimit < 1) {
            throw new IllegalArgumentException("queueLimit must be >= 1, was " + queueLimit);
        }
        if (maxRetries < 0) {
            throw new IllegalArgumentException("maxRetries must be >= 0, was " + maxRetries);
        }
        if (seedsPerConfiguration < 1) {
            throw new IllegalArgumentException("seedsPerConfiguration must be >= 1, was "
                    + seedsPerConfiguration);
        }
        if (circuitBreaker == null) {
            throw new NullPointerException("circuitBreaker");
        }
        requireFraction(degradedAdmission, "degradedAdmission");
        requireFraction(recoveringInitialAdmission, "recoveringInitialAdmission");
        requireFraction(ewmaAlpha, "ewmaAlpha");
    }

    /** Returns a copy with another polling probe interval (SRS §5.5.3 sweep). */
    public SimulationParameters withProbeInterval(double seconds) {
        return new SimulationParameters(seconds, probeTimeout, heartbeatInterval, heartbeatTimeout,
                requestTimeout, queueLimit, maxRetries, circuitBreaker, slowStartWindow,
                degradedAdmission, recoveringInitialAdmission, ewmaAlpha, seedsPerConfiguration);
    }

    /** Returns a copy with another heartbeat interval (SRS §5.5.3 sweep). */
    public SimulationParameters withHeartbeatInterval(double seconds) {
        return new SimulationParameters(probeInterval, probeTimeout, seconds, heartbeatTimeout,
                requestTimeout, queueLimit, maxRetries, circuitBreaker, slowStartWindow,
                degradedAdmission, recoveringInitialAdmission, ewmaAlpha, seedsPerConfiguration);
    }

    /** Returns a copy with another heartbeat timeout (SRS §5.5.3 sweep). */
    public SimulationParameters withHeartbeatTimeout(double seconds) {
        return new SimulationParameters(probeInterval, probeTimeout, heartbeatInterval, seconds,
                requestTimeout, queueLimit, maxRetries, circuitBreaker, slowStartWindow,
                degradedAdmission, recoveringInitialAdmission, ewmaAlpha, seedsPerConfiguration);
    }

    private static void requirePositive(double value, String name) {
        if (!Double.isFinite(value) || value <= 0) {
            throw new IllegalArgumentException(name + " must be finite and > 0, was " + value);
        }
    }

    private static void requireFraction(double value, String name) {
        if (!(value > 0 && value <= 1)) {
            throw new IllegalArgumentException(name + " must be in (0, 1], was " + value);
        }
    }
}
