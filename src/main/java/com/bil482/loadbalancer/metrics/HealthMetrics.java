package com.bil482.loadbalancer.metrics;

import com.bil482.loadbalancer.core.Outcome;
import com.bil482.loadbalancer.health.EventListener;
import com.bil482.loadbalancer.health.HealthEvent;
import com.bil482.loadbalancer.health.RequestCompletedEvent;
import com.bil482.loadbalancer.server.state.HealthStatus;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.OptionalDouble;
import java.util.Set;
import java.util.function.LongSupplier;

/**
 * Pattern: Observer (ConcreteObserver).
 * Intent: measure failure detection and recovery from the monitor's notifications.
 * Motivation: actual fault times and observed health times are different (UC-03 step 7).
 * Improvement: faults supply timestamps without coupling commands or monitors to reporting.
 * Metric: one health subscriber, zero publisher changes; each episode contributes at most
 * one detection and one recovery sample (UC-03.1 R4, SRS §5.5.4).
 *
 * <p>The CSV has one timing cell per run. With several faults/backends it contains the
 * arithmetic mean of completed observations, not the last backend's value. A new failure
 * interrupts an unfinished recovery. FAILED final outcomes count only for their affected
 * backend, until DOWN or an actual restart; retries that ultimately succeed do not count.
 */
final class HealthMetrics implements EventListener<HealthEvent> {
    private final Map<String, Episode> episodes = new LinkedHashMap<>();
    private final LongSupplier messages;
    private Long frozenMessages;
    private long detectionCount;
    private double detectionMean;
    private long recoveryCount;
    private double recoveryMean;
    private long failedBeforeDetection;

    HealthMetrics(Set<String> backends, LongSupplier messages) {
        backends.forEach(id -> episodes.put(id, null));
        this.messages = Objects.requireNonNull(messages, "messages");
    }

    void recordFailure(String backend, double time) {
        Episode current = episode(backend, time);
        if (current != null) {
            current.requireTime(time);
            if (current.restartedAt == null) {
                current.latestTime = time; // repeated fail is a no-op, as in UC-05 3a
                return;
            }
        }
        episodes.put(backend, new Episode(time));
    }

    void recordRestart(String backend, double time) {
        Episode current = episode(backend, time);
        if (current != null) {
            current.requireTime(time);
            if (current.restartedAt == null) {
                current.restartedAt = time;
            }
            current.latestTime = time;
        }
    }

    @Override
    public void onEvent(HealthEvent event) {
        Objects.requireNonNull(event, "event");
        Episode current = episode(event.backend(), event.time());
        if (current == null) {
            return; // slowdown or an externally supplied state has no actual failure origin
        }
        current.requireTime(event.time());
        current.latestTime = event.time();
        if (event.to() == HealthStatus.DOWN && !current.detected) {
            // UC-03 step 7: actual failure -> first observed DOWN, in virtual time.
            detectionMean += (event.time() - current.failedAt - detectionMean) / ++detectionCount;
            current.detected = true;
        }
        if (event.to() == HealthStatus.HEALTHY && current.restartedAt != null && !current.recovered) {
            // UC-03.1 R4: the confirming healthy observation completes recovery.
            recoveryMean += (event.time() - current.restartedAt - recoveryMean) / ++recoveryCount;
            current.recovered = true;
        }
    }

    void onCompletion(RequestCompletedEvent event) {
        if (event.outcome() != Outcome.FAILED || event.backendId() == null) {
            return;
        }
        Episode current = episodes.get(event.backendId());
        if (current != null && !current.detected && event.time() >= current.failedAt
                && (current.restartedAt == null || event.time() < current.restartedAt)) {
            // Equal-time events follow the scheduler/bus order: DOWN closes the window.
            failedBeforeDetection++;
        }
    }

    OptionalDouble detectionMs() {
        return detectionCount == 0 ? OptionalDouble.empty() : OptionalDouble.of(detectionMean * 1000);
    }

    OptionalDouble recoveryMs() {
        return recoveryCount == 0 ? OptionalDouble.empty() : OptionalDouble.of(recoveryMean * 1000);
    }

    long failedBeforeDetection() {
        return failedBeforeDetection;
    }

    long monitoringMessages() {
        long count = frozenMessages == null ? messages.getAsLong() : frozenMessages;
        if (count < 0) {
            throw new IllegalArgumentException("monitoring message count must be >= 0, was " + count);
        }
        return count;
    }

    void freezeMessages() {
        if (frozenMessages == null) {
            frozenMessages = monitoringMessages();
        }
    }

    private Episode episode(String backend, double time) {
        Objects.requireNonNull(backend, "backend");
        if (!episodes.containsKey(backend)) {
            throw new IllegalArgumentException("unknown backend: " + backend + "; valid ids: " + episodes.keySet());
        }
        if (!Double.isFinite(time) || time < 0) {
            throw new IllegalArgumentException("time must be finite and >= 0, was " + time);
        }
        return episodes.get(backend);
    }

    private static final class Episode {
        private final double failedAt;
        private double latestTime;
        private Double restartedAt;
        private boolean detected;
        private boolean recovered;

        private Episode(double time) {
            failedAt = time;
            latestTime = time;
        }

        private void requireTime(double time) {
            if (time < latestTime) {
                throw new IllegalArgumentException("time " + time + " precedes backend's last observation " + latestTime);
            }
        }
    }
}
