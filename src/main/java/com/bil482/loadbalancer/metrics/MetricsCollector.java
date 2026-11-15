package com.bil482.loadbalancer.metrics;

import com.bil482.loadbalancer.core.Outcome;
import com.bil482.loadbalancer.health.EventBus;
import com.bil482.loadbalancer.health.EventListener;
import com.bil482.loadbalancer.health.RequestCompletedEvent;
import com.bil482.loadbalancer.server.Backend;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.OptionalDouble;

/**
 * Pattern: Observer (ConcreteObserver).
 * Intent: collect final request outcomes without coupling traffic management to reporting.
 * Motivation: UC-04 needs per-run statistics from the existing completion notifications.
 * Improvement: each run owns its collector and can detach it when finished.
 * Metric: adds one completion subscriber and changes zero publisher files (SRS PF-6).
 */
public final class MetricsCollector implements EventListener<RequestCompletedEvent>, AutoCloseable {
    private final EventBus bus;
    private final Map<String, Integer> capacities = new LinkedHashMap<>();
    private final Map<String, Long> backendCounts = new LinkedHashMap<>();
    private final long[] outcomes = new long[Outcome.values().length];
    private final LatencyRecorder latencies = new LatencyRecorder();

    public MetricsCollector(EventBus bus, List<? extends Backend> backends) {
        this.bus = Objects.requireNonNull(bus, "bus");
        for (Backend backend : List.copyOf(Objects.requireNonNull(backends, "backends"))) {
            String id = Objects.requireNonNull(backend.id(), "backend.id");
            if (id.isBlank() || backend.capacity() <= 0 || capacities.putIfAbsent(id, backend.capacity()) != null) {
                throw new IllegalArgumentException("backends need unique nonblank ids and positive capacities");
            }
            backendCounts.put(id, 0L);
        }
        bus.subscribe(RequestCompletedEvent.class, this);
    }

    @Override
    public void onEvent(RequestCompletedEvent event) {
        Objects.requireNonNull(event, "event");
        if (!Double.isFinite(event.time()) || !Double.isFinite(event.latency())) {
            throw new IllegalArgumentException("completion time and latency must be finite");
        }
        if (event.backendId() != null && !capacities.containsKey(event.backendId())) {
            throw new IllegalArgumentException("unknown backend: " + event.backendId());
        }
        if (event.outcome() == Outcome.SUCCESS) {
            latencies.record(event.latency());
        }
        outcomes[event.outcome().ordinal()]++;
        if (event.backendId() != null) {
            backendCounts.compute(event.backendId(), (id, count) -> count + 1);
        }
    }

    /**
     * UC-04 step 5: snapshot a completed run using its elapsed virtual time, including drain.
     * Load counts all final outcomes attributed to a backend. Shares divide by all outcomes,
     * including unrouted rejections; those rejections contribute no backend load.
     * Empty runs have zero rates, latency, availability, fairness and shares.
     * Fault timings and monitoring counters are supplied by the health integration in #86.
     */
    public RunReport report(String scenario, String strategy, String monitor, long seed, double durationSeconds) {
        if (!Double.isFinite(durationSeconds) || durationSeconds < 0) {
            throw new IllegalArgumentException("duration must be finite and >= 0");
        }
        long succeeded = outcomes[Outcome.SUCCESS.ordinal()];
        long failed = outcomes[Outcome.FAILED.ordinal()];
        long timedOut = outcomes[Outcome.TIMEOUT.ordinal()];
        long rejected = outcomes[Outcome.REJECTED_NO_BACKEND.ordinal()]
                + outcomes[Outcome.REJECTED_CIRCUIT_OPEN.ordinal()] + outcomes[Outcome.REJECTED_QUEUE_FULL.ordinal()];
        long total = succeeded + failed + timedOut + rejected;
        if (durationSeconds == 0 && succeeded > 0) {
            throw new IllegalArgumentException("successful requests require positive run duration");
        }
        Map<String, Double> shares = new LinkedHashMap<>();
        double[] normalizedLoads = new double[capacities.size()];
        int index = 0;
        for (Map.Entry<String, Integer> backend : capacities.entrySet()) {
            long count = backendCounts.get(backend.getKey());
            shares.put(backend.getKey(), total == 0 ? 0 : 100.0 * count / total);
            normalizedLoads[index++] = (double) count / backend.getValue();
        }
        return new RunReport(scenario, strategy, monitor, seed, total,
                latencies.mean() * 1000, latencies.percentile(0.50) * 1000,
                latencies.percentile(0.95) * 1000, latencies.percentile(0.99) * 1000,
                durationSeconds == 0 ? 0 : succeeded / durationSeconds, succeeded, failed, timedOut, rejected,
                total == 0 ? 0 : 100.0 * succeeded / total, FairnessIndex.jain(normalizedLoads),
                OptionalDouble.empty(), OptionalDouble.empty(), 0, 0, shares);
    }

    @Override
    public void close() {
        bus.unsubscribe(RequestCompletedEvent.class, this);
    }
}
