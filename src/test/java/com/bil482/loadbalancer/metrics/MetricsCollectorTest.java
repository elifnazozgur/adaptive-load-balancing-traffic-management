package com.bil482.loadbalancer.metrics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bil482.loadbalancer.balancer.LoadBalancer;
import com.bil482.loadbalancer.balancer.strategy.RoundRobinStrategy;
import com.bil482.loadbalancer.core.Outcome;
import com.bil482.loadbalancer.core.Request;
import com.bil482.loadbalancer.engine.EventScheduler;
import com.bil482.loadbalancer.engine.SimulationClock;
import com.bil482.loadbalancer.health.EventBus;
import com.bil482.loadbalancer.health.RequestCompletedEvent;
import com.bil482.loadbalancer.server.Backend;
import com.bil482.loadbalancer.server.BackendServer;
import com.bil482.loadbalancer.server.ServerConfig;
import com.bil482.loadbalancer.server.ServerRegistry;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class MetricsCollectorTest {
    private final EventBus bus = new EventBus();
    private final EventScheduler scheduler = new EventScheduler(new SimulationClock());
    private final List<Backend> backends = List.of(
            new BackendServer(new ServerConfig("S2", 2, 1), scheduler),
            new BackendServer(new ServerConfig("S1", 1, 1), scheduler));

    @Test
    void observesRealRoutingWithoutChangingPublisher() {
        try (MetricsCollector collector = new MetricsCollector(bus, backends)) {
            LoadBalancer balancer = new LoadBalancer(new ServerRegistry(backends),
                    new RoundRobinStrategy(), bus, scheduler);
            for (int index = 0; index < 4; index++) {
                balancer.handle(new Request("r" + index, 0, 1, 1), response -> { });
            }
            scheduler.runUntil(2);
            RunReport report = report(collector, 2);
            assertEquals(4, report.requests());
            assertEquals(4, report.succeeded());
            assertEquals(1125, report.avgMs());
            assertEquals(1000, report.p50Ms());
            assertEquals(2000, report.p95Ms());
            assertEquals(2000, report.p99Ms());
            assertEquals(2, report.throughputRps());
            assertEquals(100, report.availabilityPct());
            assertEquals(0.9, report.fairness(), 1e-12);
            assertEquals(List.of("S2", "S1"), new ArrayList<>(report.backendShares().keySet()));
            assertEquals(50, report.backendShares().get("S1"));
            assertTrue(report.detectionMs().isEmpty());
            assertTrue(report.recoveryMs().isEmpty());
            assertEquals(0, report.failedBeforeDetection());
            assertEquals(0, report.monitoringMsgs());
        }
    }

    @Test
    void countsEveryOutcomeButOnlySuccessfulLatency() {
        try (MetricsCollector collector = new MetricsCollector(bus, backends)) {
            publish("S2", 0.1, Outcome.SUCCESS);
            publish("S2", 0.3, Outcome.SUCCESS);
            publish("S1", 50, Outcome.FAILED);
            publish(null, 20, Outcome.TIMEOUT);
            publish(null, 0, Outcome.REJECTED_NO_BACKEND);
            publish("S2", 0, Outcome.REJECTED_CIRCUIT_OPEN);
            publish("S1", 0, Outcome.REJECTED_QUEUE_FULL);
            RunReport report = report(collector, 10);
            assertEquals(7, report.requests());
            assertEquals(2, report.succeeded());
            assertEquals(1, report.failed());
            assertEquals(1, report.timedOut());
            assertEquals(3, report.rejected());
            assertEquals(200, report.avgMs(), 1e-12);
            assertEquals(100, report.p50Ms());
            assertEquals(300, report.p95Ms());
            assertEquals(300, report.p99Ms());
            assertEquals(0.2, report.throughputRps());
            assertEquals(200.0 / 7, report.availabilityPct());
            assertEquals(FairnessIndex.jain(1.5, 2), report.fairness());
            assertEquals(300.0 / 7, report.backendShares().get("S2"));
        }
    }

    @Test
    void snapshotIsImmutableAndCloseDetachesOnlyThisCollector() {
        MetricsCollector first = new MetricsCollector(bus, backends);
        try (MetricsCollector second = new MetricsCollector(bus, backends)) {
            publish("S1", 1, Outcome.SUCCESS);
            RunReport snapshot = report(first, 1);
            assertThrows(UnsupportedOperationException.class, () -> snapshot.backendShares().put("S1", 0.0));
            first.close();
            first.close();
            publish("S2", 2, Outcome.SUCCESS);
            assertEquals(1, report(first, 2).requests());
            assertEquals(2, report(second, 2).requests());
            assertEquals(0, snapshot.backendShares().get("S2"));
        }
    }

    @Test
    void emptyRunAndUnroutedFailureHaveNoLatencyOrLoad() {
        try (MetricsCollector collector = new MetricsCollector(bus, List.of())) {
            RunReport empty = report(collector, 0);
            assertEquals(0, empty.requests());
            assertEquals(0, empty.avgMs());
            assertEquals(0, empty.fairness());
            assertEquals(0, empty.throughputRps());
            assertEquals(0, empty.availabilityPct());
            assertTrue(empty.backendShares().isEmpty());
            new LoadBalancer(new ServerRegistry(List.of()), new RoundRobinStrategy(), bus, scheduler)
                    .handle(new Request("r", 0, 1, 1), r -> { });
            assertEquals(1, report(collector, 0).rejected());
        }
    }

    @Test
    void rejectsInvalidEventsAndDurationsWithoutPartialCounts() {
        try (MetricsCollector collector = new MetricsCollector(bus, backends)) {
            assertThrows(IllegalArgumentException.class, () -> publish("unknown", 1, Outcome.SUCCESS));
            assertThrows(IllegalArgumentException.class,
                    () -> publish("S1", Double.POSITIVE_INFINITY, Outcome.SUCCESS));
            assertEquals(0, report(collector, 1).requests());
            for (double invalid : new double[]{-1, Double.NaN, Double.POSITIVE_INFINITY}) {
                assertThrows(IllegalArgumentException.class, () -> report(collector, invalid));
            }
            publish("S1", 1, Outcome.SUCCESS);
            assertThrows(IllegalArgumentException.class, () -> report(collector, 0));
        }
        assertThrows(IllegalArgumentException.class,
                () -> new MetricsCollector(bus, List.of(backends.get(0), backends.get(0))));
    }

    private void publish(String backend, double latency, Outcome outcome) {
        bus.publish(new RequestCompletedEvent(100, backend, latency, outcome));
    }

    private RunReport report(MetricsCollector collector, double duration) {
        return collector.report("EQUAL", "ROUND_ROBIN", "POLLING", 42, duration);
    }
}
