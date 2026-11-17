package com.bil482.loadbalancer.experiment;

import com.bil482.loadbalancer.balancer.strategy.StrategyType;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;

/**
 * Immutable configuration of one experiment (SRS UC-04 step 2): every combination of
 * scenario × strategy × monitor × seed is one run.
 *
 * @param scenarios  scenarios in run order
 * @param strategies strategies in run order
 * @param monitors   failure detectors in run order
 * @param seeds      run seeds in run order; each seed feeds independent arrival, cost and
 *                   routing streams (SRS PF-6)
 * @param requests   requests per run, ignored by scenarios with a fixed duration
 * @param parameters timing and threshold values (SRS §5.5.1)
 */
public record ExperimentConfig(List<ScenarioType> scenarios, List<StrategyType> strategies,
                               List<MonitorType> monitors, List<Long> seeds, long requests,
                               SimulationParameters parameters) {

    /** Largest number of requests per run (SRS UC-01 frequency, NFR-P1). */
    public static final long MAX_REQUESTS = 1_000_000;

    /**
     * @throws NullPointerException     if an argument or an element is {@code null}
     * @throws IllegalArgumentException if a list is empty or has a duplicate, or
     *                                  {@code requests} is outside 1 to {@link #MAX_REQUESTS}
     */
    public ExperimentConfig {
        scenarios = distinct(scenarios, "scenarios");
        strategies = distinct(strategies, "strategies");
        monitors = distinct(monitors, "monitors");
        seeds = distinct(seeds, "seeds");
        Objects.requireNonNull(parameters, "parameters");
        if (requests < 1 || requests > MAX_REQUESTS) {
            throw new IllegalArgumentException("requests must be between 1 and " + MAX_REQUESTS
                    + ", was " + requests);
        }
    }

    /** Number of runs: scenarios × strategies × monitors × seeds (the N of UI-5). */
    public int runCount() {
        return Math.multiplyExact(Math.multiplyExact(scenarios.size(), strategies.size()),
                Math.multiplyExact(monitors.size(), seeds.size()));
    }

    private static <T> List<T> distinct(List<T> values, String name) {
        List<T> copy = List.copyOf(Objects.requireNonNull(values, name));
        if (copy.isEmpty()) {
            throw new IllegalArgumentException(name + " must not be empty");
        }
        if (new HashSet<>(copy).size() != copy.size()) {
            throw new IllegalArgumentException(name + " must not contain duplicates");
        }
        return copy;
    }
}
