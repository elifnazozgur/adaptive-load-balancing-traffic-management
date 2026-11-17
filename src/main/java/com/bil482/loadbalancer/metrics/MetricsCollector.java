package com.bil482.loadbalancer.metrics;

import com.bil482.loadbalancer.core.Outcome;
import com.bil482.loadbalancer.health.EventBus;
import com.bil482.loadbalancer.health.EventListener;
import com.bil482.loadbalancer.health.HealthEvent;
import com.bil482.loadbalancer.health.HealthMonitor;
import com.bil482.loadbalancer.health.RequestCompletedEvent;
import com.bil482.loadbalancer.server.Backend;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.LongSupplier;

/**
 * Pattern: Observer (ConcreteObserver).
 * Intent: collect final request outcomes without coupling traffic management to reporting.
 * Motivation: UC-04 needs per-run statistics from the existing completion notifications.
 * Improvement: each run owns its collector and can detach it when finished.
 * Metric: adds completion and health subscribers and changes zero publisher files (SRS PF-6).
 */
public final class MetricsCollector implements EventListener<RequestCompletedEvent>, AutoCloseable {
    private final EventBus bus;
    private final Map<String, Integer> capacities = new LinkedHashMap<>();
    private final Map<String, Long> backendCounts = new LinkedHashMap<>();
    private final long[] outcomes = new long[Outcome.values().length];
    private final LatencyRecorder latencies = new LatencyRecorder();
    private final HealthMetrics healthMetrics;

    /** Request and health statistics without a monitoring-message source (legacy wiring). */
    public MetricsCollector(EventBus bus, List<? extends Backend> backends) {
        this(bus, backends, () -> 0);
    }

    /**
     * Wires the selected monitor's counter; the runner still owns start/stop (UC-04 step 3).
     * Fault execution must call {@link #recordFailure} before crashing a backend and
     * {@link #recordRestart} after restarting it, using the actual virtual execution time.
     */
    public MetricsCollector(EventBus bus, List<? extends Backend> backends, HealthMonitor monitor) {
        this(bus, backends, Objects.requireNonNull(monitor, "monitor")::messagesExchanged);
    }

    private MetricsCollector(EventBus bus, List<? extends Backend> backends, LongSupplier messages) {
        this.bus = Objects.requireNonNull(bus, "bus");
        for (Backend backend : List.copyOf(Objects.requireNonNull(backends, "backends"))) {
            String id = Objects.requireNonNull(backend.id(), "backend.id");
            if (id.isBlank() || backend.capacity() <= 0 || capacities.putIfAbsent(id, backend.capacity()) != null) {
                throw new IllegalArgumentException("backends need unique nonblank ids and positive capacities");
            }
            backendCounts.put(id, 0L);
        }
        healthMetrics = new HealthMetrics(capacities.keySet(), messages);
        bus.subscribe(RequestCompletedEvent.class, this);
        bus.subscribe(HealthEvent.class, healthListener());
    }

    /** Stable Observer subscribed by this collector and detached by {@link #close()}. */
    public EventListener<HealthEvent> healthListener() {
        return healthMetrics;
    }

    /**
     * Records actual failure time, in seconds, immediately before crash callbacks execute.
     * Repeating a fail without an intervening restart preserves its original timestamp.
     * This records ground truth only; it publishes no observed-health event (UC-05 step 5).
     */
    public void recordFailure(String backend, double time) {
        healthMetrics.recordFailure(backend, time);
    }

    /** Records an actual restart; a restart without a preceding failure adds no fault sample. */
    public void recordRestart(String backend, double time) {
        healthMetrics.recordRestart(backend, time);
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
        healthMetrics.onCompletion(event);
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
     * Fault timings are the mean over completed failure/recovery observations in this run;
     * incomplete or absent observations remain empty. Monitoring messages count all checks,
     * including healthy checks. The selected monitor must be supplied to the constructor.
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
                healthMetrics.detectionMs(), healthMetrics.recoveryMs(),
                healthMetrics.failedBeforeDetection(), healthMetrics.monitoringMessages(), shares);
    }

    @Override
    public void close() {
        healthMetrics.freezeMessages();
        bus.unsubscribe(RequestCompletedEvent.class, this);
        bus.unsubscribe(HealthEvent.class, healthListener());
    }
}
