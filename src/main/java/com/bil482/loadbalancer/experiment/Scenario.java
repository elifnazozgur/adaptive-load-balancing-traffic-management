package com.bil482.loadbalancer.experiment;

import com.bil482.loadbalancer.engine.RateProfile;
import com.bil482.loadbalancer.server.ServerConfig;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.OptionalDouble;
import java.util.Set;

/**
 * Immutable description of one workload scenario (SRS §5.5.2, UC-04): the backends, the
 * Poisson arrival rate over time, the request-cost model and the fault timeline.
 *
 * @param name     scenario name, as written to the CSV
 * @param backends backend configurations in routing and CSV column order
 * @param arrivals arrival rate in requests per simulation second over time
 * @param cost     request-cost model
 * @param timeline fault-injection steps in time order; empty when there is none
 * @param duration fixed run length in simulation seconds, or empty when the run length is
 *                 set by the number of requests. A scenario with a duration ignores
 *                 {@code --requests} (SRS §5.5.2).
 */
public record Scenario(String name, List<ServerConfig> backends, RateProfile arrivals, CostModel cost,
                       List<TimelineEvent> timeline, OptionalDouble duration) {

    /**
     * @throws NullPointerException     if an argument or an element is {@code null}
     * @throws IllegalArgumentException if the name is blank, there is no backend, two
     *                                  backends share an id, a timeline step targets an
     *                                  unknown backend or is out of order, or the duration
     *                                  is not positive and finite
     */
    public Scenario {
        if (Objects.requireNonNull(name, "name").isBlank()) {
            throw new IllegalArgumentException("name must not be blank");
        }
        backends = List.copyOf(Objects.requireNonNull(backends, "backends"));
        Objects.requireNonNull(arrivals, "arrivals");
        Objects.requireNonNull(cost, "cost");
        timeline = List.copyOf(Objects.requireNonNull(timeline, "timeline"));
        Objects.requireNonNull(duration, "duration");
        if (backends.isEmpty()) {
            throw new IllegalArgumentException("a scenario needs at least one backend");
        }
        Set<String> ids = new HashSet<>();
        for (ServerConfig backend : backends) {
            if (!ids.add(backend.id())) {
                throw new IllegalArgumentException("duplicate backend id: " + backend.id());
            }
        }
        double previous = 0.0;
        for (TimelineEvent event : timeline) {
            if (!ids.contains(event.backendId())) {
                throw new IllegalArgumentException("timeline step targets unknown backend '"
                        + event.backendId() + "'");
            }
            if (event.time() < previous) {
                throw new IllegalArgumentException("timeline steps must be in time order");
            }
            previous = event.time();
        }
        if (duration.isPresent() && !(Double.isFinite(duration.getAsDouble()) && duration.getAsDouble() > 0)) {
            throw new IllegalArgumentException("duration must be finite and > 0, was " + duration.getAsDouble());
        }
    }

    /** Whether the run length is fixed in simulation time and {@code --requests} is ignored. */
    public boolean hasFixedDuration() {
        return duration.isPresent();
    }
}
