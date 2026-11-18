package com.bil482.loadbalancer.experiment;

import com.bil482.loadbalancer.balancer.strategy.StrategyType;
import java.util.Objects;

/**
 * One run of an experiment: a scenario × strategy × monitor × seed combination with its
 * parameters (SRS UC-04 step 3).
 *
 * @param scenario       the scenario to run
 * @param strategy       the load-balancing strategy at the start of the run
 * @param monitor        the failure detector
 * @param seed           seed of the run's independent arrival, cost and routing streams
 * @param requests       requests to send; ignored by a scenario with a fixed duration
 * @param parameters     timing and threshold values (SRS §5.5.1)
 * @param circuitBreaker whether every backend is wrapped in a circuit-breaker proxy
 * @param retry          whether failed attempts are retried (SRS §5.5.3 grid)
 */
public record RunSpec(ScenarioType scenario, StrategyType strategy, MonitorType monitor, long seed,
                      long requests, SimulationParameters parameters, boolean circuitBreaker, boolean retry) {

    /**
     * @throws NullPointerException     if an object argument is {@code null}
     * @throws IllegalArgumentException if {@code requests} is outside 1 to
     *                                  {@link ExperimentConfig#MAX_REQUESTS}
     */
    public RunSpec {
        Objects.requireNonNull(scenario, "scenario");
        Objects.requireNonNull(strategy, "strategy");
        Objects.requireNonNull(monitor, "monitor");
        Objects.requireNonNull(parameters, "parameters");
        if (requests < 1 || requests > ExperimentConfig.MAX_REQUESTS) {
            throw new IllegalArgumentException("requests must be between 1 and "
                    + ExperimentConfig.MAX_REQUESTS + ", was " + requests);
        }
    }

    /** A run with circuit breaker and retry on, as in the predefined scenarios. */
    public static RunSpec of(ScenarioType scenario, StrategyType strategy, MonitorType monitor, long seed,
                             long requests, SimulationParameters parameters) {
        return new RunSpec(scenario, strategy, monitor, seed, requests, parameters, true, true);
    }
}
