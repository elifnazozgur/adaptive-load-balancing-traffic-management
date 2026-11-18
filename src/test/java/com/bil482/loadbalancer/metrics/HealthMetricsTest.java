package com.bil482.loadbalancer.metrics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bil482.loadbalancer.balancer.LoadBalancer;
import com.bil482.loadbalancer.balancer.strategy.RoundRobinStrategy;
import com.bil482.loadbalancer.core.Outcome;
import com.bil482.loadbalancer.core.Request;
import com.bil482.loadbalancer.engine.EventScheduler;
import com.bil482.loadbalancer.engine.SimulationClock;
import com.bil482.loadbalancer.health.EventBus;
import com.bil482.loadbalancer.health.HealthEvent;
import com.bil482.loadbalancer.health.HealthMonitor;
import com.bil482.loadbalancer.health.PollingHealthMonitor;
import com.bil482.loadbalancer.health.RequestCompletedEvent;
import com.bil482.loadbalancer.server.BackendServer;
import com.bil482.loadbalancer.server.ServerConfig;
import com.bil482.loadbalancer.server.ServerRegistry;
import com.bil482.loadbalancer.server.state.HealthStatus;
import java.util.List;
import org.junit.jupiter.api.Test;

class HealthMetricsTest {
    private final EventScheduler scheduler = new EventScheduler(new SimulationClock());
    private final EventBus bus = new EventBus();
    private final BackendServer s1 = new BackendServer(new ServerConfig("S1", 10, 1), scheduler);
    private final BackendServer s2 = new BackendServer(new ServerConfig("S2", 10, 1), scheduler);
    private final List<BackendServer> servers = List.of(s1, s2);
    private final PollingHealthMonitor monitor = new PollingHealthMonitor(servers, bus, scheduler);

    @Test
    void measuresActualFaultToObservationAndRestartToConfirmedRecovery() {
        // UC-03 step 7 / UC-03.1 R4: real polling, queue crash callbacks and final outcomes.
        try (MetricsCollector metrics = new MetricsCollector(bus, servers, monitor)) {
            LoadBalancer balancer = new LoadBalancer(new ServerRegistry(List.of(s1)),
                    new RoundRobinStrategy(), bus, scheduler);
            balancer.handle(new Request("in-flight", 0, 1, 10), response -> { });
            monitor.start();
            scheduler.schedule(0.1, () -> {
                metrics.recordFailure("S1", scheduler.now());
                s1.crash();
            });
            scheduler.schedule(0.2, () -> balancer.handle(
                    new Request("before-down", 0.2, 1, 1), response -> { }));
            scheduler.schedule(0.6, () -> balancer.handle(
                    new Request("after-down", 0.6, 1, 1), response -> { }));
            scheduler.schedule(1.1, () -> {
                s1.restart();
                metrics.recordRestart("S1", scheduler.now());
            });
            scheduler.runUntil(2);
            RunReport partial = report(metrics, 2);
            assertEquals(400, partial.detectionMs().orElseThrow(), 1e-9);
            assertTrue(partial.recoveryMs().isEmpty());
            assertEquals(2, partial.failedBeforeDetection());

            scheduler.runUntil(12);
            monitor.stop();
            RunReport complete = report(metrics, 12);
            assertEquals(10400, complete.recoveryMs().orElseThrow(), 1e-9);
            assertEquals(96, complete.monitoringMsgs()); // 24 rounds * 2 servers * 2 messages
            assertEquals(2, complete.failed()); // the request routed while server-1 is DOWN is filtered out (#84)
            assertEquals(1, complete.rejected());
            assertTrue(partial.recoveryMs().isEmpty()); // the earlier report is a snapshot
            String[] row = CsvExporter.toCsv(List.of(complete)).split("\r\n")[1].split(",", -1);
            assertEquals(List.of("400.000", "10400.000", "2", "96"),
                    List.of(row[16], row[17], row[18], row[19]));
        }
    }

    @Test
    void healthyChecksStillCountMessagesWithoutInventingFaultTimings() {
        try (MetricsCollector metrics = new MetricsCollector(bus, servers, monitor)) {
            monitor.start();
            scheduler.runUntil(5);
            monitor.stop();
            RunReport report = report(metrics, 5);
            assertTrue(report.detectionMs().isEmpty());
            assertTrue(report.recoveryMs().isEmpty());
            assertEquals(0, report.failedBeforeDetection());
            assertEquals(40, report.monitoringMsgs());
        }
    }

    @Test
    void countsOnlyAffectedFailedFinalOutcomesBeforeDownInDeliveryOrder() {
        try (MetricsCollector metrics = new MetricsCollector(bus, servers)) {
            completed("S1", 0.9, Outcome.FAILED);
            metrics.recordFailure("S1", 1);
            completed("S2", 1.1, Outcome.FAILED);
            completed("S1", 1.2, Outcome.TIMEOUT);
            completed("S1", 1.3, Outcome.REJECTED_CIRCUIT_OPEN);
            completed("S2", 1.4, Outcome.SUCCESS); // a retry that ultimately succeeds
            completed("S1", 1.5, Outcome.FAILED);
            completed(null, 1.6, Outcome.FAILED);
            completed("S1", 2, Outcome.FAILED);
            health("S1", HealthStatus.HEALTHY, HealthStatus.DOWN, 2);
            completed("S1", 2, Outcome.FAILED); // same time, delivered after DOWN
            assertEquals(2, report(metrics, 3).failedBeforeDetection());
        }
    }

    @Test
    void repeatedFailAndRestartKeepTheFirstEffectiveExecutionTimes() {
        try (MetricsCollector metrics = new MetricsCollector(bus, servers)) {
            metrics.recordRestart("S1", 0); // no fault, as with a degradation-only restart
            metrics.recordFailure("S1", 1);
            metrics.recordFailure("S1", 2);
            health("S1", HealthStatus.HEALTHY, HealthStatus.DOWN, 3);
            health("S1", HealthStatus.HEALTHY, HealthStatus.DOWN, 3); // no duplicate sample
            metrics.recordRestart("S1", 4);
            health("S1", HealthStatus.DOWN, HealthStatus.RECOVERING, 4.5);
            metrics.recordRestart("S1", 5);
            health("S1", HealthStatus.RECOVERING, HealthStatus.HEALTHY, 14.5);
            assertEquals(2000, report(metrics, 15).detectionMs().orElseThrow());
            assertEquals(10500, report(metrics, 15).recoveryMs().orElseThrow());
        }
    }

    @Test
    void averagesCompletedEpisodesAcrossBackendsAndDropsInterruptedRecoveries() {
        try (MetricsCollector metrics = new MetricsCollector(bus, servers)) {
            metrics.recordFailure("S1", 1);
            health("S1", HealthStatus.HEALTHY, HealthStatus.DOWN, 1.5);
            metrics.recordFailure("S2", 2);
            health("S2", HealthStatus.HEALTHY, HealthStatus.DOWN, 3);
            metrics.recordRestart("S1", 4);
            health("S1", HealthStatus.DOWN, HealthStatus.RECOVERING, 4.5);
            metrics.recordFailure("S1", 5);
            health("S1", HealthStatus.RECOVERING, HealthStatus.DOWN, 5.25);
            metrics.recordRestart("S1", 6);
            health("S1", HealthStatus.DOWN, HealthStatus.RECOVERING, 6.5);
            metrics.recordRestart("S2", 7);
            health("S2", HealthStatus.DOWN, HealthStatus.RECOVERING, 7.5);
            health("S1", HealthStatus.RECOVERING, HealthStatus.HEALTHY, 16.5);
            health("S2", HealthStatus.RECOVERING, HealthStatus.HEALTHY, 18.5);
            assertEquals(1750.0 / 3, report(metrics, 19).detectionMs().orElseThrow(), 1e-9);
            assertEquals(11000, report(metrics, 19).recoveryMs().orElseThrow());
        }
    }

    @Test
    void absentOrIncompleteFaultsHaveEmptyTimingCells() {
        try (MetricsCollector metrics = new MetricsCollector(bus, servers)) {
            health("S1", HealthStatus.HEALTHY, HealthStatus.DEGRADED, 1);
            health("S1", HealthStatus.DEGRADED, HealthStatus.HEALTHY, 2);
            assertTrue(report(metrics, 2).detectionMs().isEmpty());
            assertTrue(report(metrics, 2).recoveryMs().isEmpty());
            metrics.recordFailure("S1", 3);
            assertTrue(report(metrics, 3).detectionMs().isEmpty());
            health("S1", HealthStatus.HEALTHY, HealthStatus.DOWN, 3.5);
            assertEquals(500, report(metrics, 4).detectionMs().orElseThrow());
            assertTrue(report(metrics, 4).recoveryMs().isEmpty());
        }
    }

    @Test
    void anUndetectedRestartClosesTheFailureCountingWindow() {
        try (MetricsCollector metrics = new MetricsCollector(bus, servers)) {
            metrics.recordFailure("S1", 1);
            completed("S1", 1.1, Outcome.FAILED);
            metrics.recordRestart("S1", 1.2);
            completed("S1", 1.3, Outcome.FAILED);
            assertEquals(1, report(metrics, 2).failedBeforeDetection());
            assertTrue(report(metrics, 2).detectionMs().isEmpty());
        }
    }

    @Test
    void closeDetachesTheStableHealthListenerAndFreezesTheMonitorCounter() {
        MetricsCollector metrics = new MetricsCollector(bus, servers, monitor);
        assertSame(metrics.healthListener(), metrics.healthListener());
        bus.subscribe(HealthEvent.class, metrics.healthListener()); // idempotent bus registration
        monitor.start();
        metrics.recordFailure("S1", 0);
        s1.crash();
        scheduler.runUntil(0.5);
        s1.restart();
        metrics.recordRestart("S1", scheduler.now());
        metrics.close();
        metrics.close();
        scheduler.runUntil(12);
        monitor.stop();
        assertEquals(500, report(metrics, 12).detectionMs().orElseThrow());
        assertTrue(report(metrics, 12).recoveryMs().isEmpty());
        assertEquals(4, report(metrics, 12).monitoringMsgs());
    }

    @Test
    void invalidFaultAndHealthInputsDoNotCreatePartialTimingSamples() {
        try (MetricsCollector metrics = new MetricsCollector(bus, servers)) {
            assertThrows(IllegalArgumentException.class, () -> metrics.recordFailure("missing", 1));
            assertThrows(IllegalArgumentException.class, () -> metrics.recordRestart("missing", 1));
            assertThrows(NullPointerException.class, () -> metrics.recordFailure(null, 1));
            for (double time : new double[]{-1, Double.NaN, Double.POSITIVE_INFINITY}) {
                assertThrows(IllegalArgumentException.class, () -> metrics.recordFailure("S1", time));
                assertThrows(IllegalArgumentException.class, () -> metrics.recordRestart("S1", time));
            }
            assertThrows(IllegalArgumentException.class,
                    () -> health("missing", HealthStatus.HEALTHY, HealthStatus.DOWN, 1));
            assertThrows(IllegalArgumentException.class,
                    () -> health("S1", HealthStatus.HEALTHY, HealthStatus.DOWN, Double.POSITIVE_INFINITY));
            metrics.recordFailure("S1", 2);
            assertThrows(IllegalArgumentException.class, () -> metrics.recordRestart("S1", 1));
            assertThrows(IllegalArgumentException.class,
                    () -> health("S1", HealthStatus.HEALTHY, HealthStatus.DOWN, 1));
            assertTrue(report(metrics, 3).detectionMs().isEmpty());
            assertTrue(report(metrics, 3).recoveryMs().isEmpty());
            assertEquals(0, report(metrics, 3).failedBeforeDetection());
        }
        assertThrows(NullPointerException.class,
                () -> new MetricsCollector(bus, servers, (HealthMonitor) null));
    }

    private void completed(String backend, double time, Outcome outcome) {
        bus.publish(new RequestCompletedEvent(time, backend, 0, outcome));
    }

    private void health(String backend, HealthStatus from, HealthStatus to, double time) {
        bus.publish(new HealthEvent(backend, from, to, time));
    }

    private RunReport report(MetricsCollector metrics, double duration) {
        return metrics.report("SERVER_FAILURE", "ROUND_ROBIN", "POLLING", 42, duration);
    }
}
