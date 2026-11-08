package com.bil482.loadbalancer.balancer.strategy;

import com.bil482.loadbalancer.core.Outcome;
import com.bil482.loadbalancer.core.Request;
import com.bil482.loadbalancer.health.EventBus;
import com.bil482.loadbalancer.health.EventListener;
import com.bil482.loadbalancer.health.RequestCompletedEvent;
import com.bil482.loadbalancer.server.Backend;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Chooses the backend with the lowest score, where the score combines the recent latency of
 * a backend with its current load (SRS §5.5.1, eq. E8):
 *
 * <pre>score = EWMA latency × (active connections + 1) ÷ weight</pre>
 *
 * <p>In PA2 all backends are HEALTHY, so the admission factor of E8 is always 1 and is left
 * out. A backend without a latency sample yet uses its nominal mean service time,
 * 1 ÷ capacity (mean request cost 1, SRS CO-7). On a tie, the first candidate in the list wins.
 *
 * <p><b>Design pattern: Strategy</b> (role: ConcreteStrategy); see {@link LoadBalancingStrategy}.
 * <ul>
 *   <li><b>Metric:</b> the backend with the lowest score is always chosen (AT-02, Adaptive).</li>
 * </ul>
 *
 * <p><b>Design pattern: Observer</b> (role: ConcreteObserver); see
 * {@link com.bil482.loadbalancer.health.EventBus}. The strategy learns latencies from
 * {@link RequestCompletedEvent}s, so the load balancer does not have to know that this
 * strategy needs them. When the strategy is replaced, the load balancer unsubscribes it
 * (UC-02 step 3).
 */
public final class AdaptiveStrategy implements LoadBalancingStrategy, EventListener<RequestCompletedEvent> {

    /** Weight of the newest sample in the moving average (SRS PR-5). */
    public static final double ALPHA = 0.2;

    private final Map<String, Double> ewmaLatency = new HashMap<>();

    /**
     * Creates the strategy and subscribes it to completion events on {@code bus}
     * (UC-02 step 3).
     *
     * @param bus the bus on which the load balancer publishes completions
     * @return the subscribed strategy
     */
    public static AdaptiveStrategy subscribedTo(EventBus bus) {
        Objects.requireNonNull(bus, "bus");
        AdaptiveStrategy strategy = new AdaptiveStrategy();
        bus.subscribe(RequestCompletedEvent.class, strategy);
        return strategy;
    }

    @Override
    public Optional<Backend> select(Request request, List<Backend> candidates) {
        Objects.requireNonNull(request, "request");
        Objects.requireNonNull(candidates, "candidates");
        Backend best = null;
        double bestScore = Double.POSITIVE_INFINITY;
        for (Backend backend : candidates) {
            double score = score(backend);
            if (score < bestScore) {
                best = backend;
                bestScore = score;
            }
        }
        return Optional.ofNullable(best);
    }

    /**
     * Returns the score of {@code backend} as defined above; lower is better.
     *
     * @param backend the backend to score
     * @return the score
     */
    double score(Backend backend) {
        return latencyEstimate(backend) * (backend.activeConnections() + 1) / backend.weight();
    }

    /**
     * Returns the smoothed latency of {@code backend}, or its nominal mean service time if
     * no request served by it has completed yet.
     *
     * @param backend the backend
     * @return latency estimate in simulation seconds
     */
    double latencyEstimate(Backend backend) {
        Double estimate = ewmaLatency.get(backend.id());
        return estimate != null ? estimate : 1.0 / backend.capacity();
    }

    /**
     * Updates the moving average of the backend that served the request. The first sample
     * of a backend is taken as it is. Only successful requests are used, because a
     * rejected request says nothing about service speed.
     */
    @Override
    public void onEvent(RequestCompletedEvent event) {
        if (event.outcome() != Outcome.SUCCESS) {
            return;
        }
        ewmaLatency.merge(event.backendId(), event.latency(),
                (old, sample) -> ALPHA * sample + (1 - ALPHA) * old);
    }

    @Override
    public String name() {
        return "ADAPTIVE";
    }
}
