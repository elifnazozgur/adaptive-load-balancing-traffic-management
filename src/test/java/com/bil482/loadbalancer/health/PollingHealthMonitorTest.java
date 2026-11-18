package com.bil482.loadbalancer.health;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bil482.loadbalancer.engine.EventScheduler;
import com.bil482.loadbalancer.engine.SimulationClock;
import com.bil482.loadbalancer.server.BackendServer;
import com.bil482.loadbalancer.server.ServerConfig;
import com.bil482.loadbalancer.server.state.HealthStatus;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class PollingHealthMonitorTest {

    private final EventScheduler scheduler = new EventScheduler(new SimulationClock());
    private final EventBus bus = new EventBus();
    private final BackendServer s1 = new BackendServer(new ServerConfig("S1", 10, 1), scheduler);
    private final BackendServer s2 = new BackendServer(new ServerConfig("S2", 10, 1), scheduler);
    private final PollingHealthMonitor monitor =
            new PollingHealthMonitor(List.of(s1, s2), bus, scheduler);
    private final List<HealthEvent> events = new ArrayList<>();

    PollingHealthMonitorTest() {
        bus.subscribe(HealthEvent.class, events::add);
    }

    @Test
    void healthyBackendsProduceNoEventsButCountMessages() {
        // UC-03 2b: a normal answer changes nothing.
        monitor.start();

        scheduler.runUntil(2.0);

        assertTrue(events.isEmpty());
        assertEquals(HealthStatus.HEALTHY, s1.status());
        assertEquals(4 * 2 * 2, monitor.messagesExchanged()); // 4 rounds, 2 backends, 2 messages
    }

    @Test
    void crashIsDetectedAtTheNextProbeAndPublishedOnce() {
        monitor.start();
        scheduler.schedule(30.1, s2::crash);

        scheduler.runUntil(32.0);

        assertEquals(List.of(new HealthEvent("S2", HealthStatus.HEALTHY, HealthStatus.DOWN, 30.5)), events);
        assertEquals(HealthStatus.DOWN, s2.status());
        assertEquals(HealthStatus.HEALTHY, s1.status());
    }

    @Test
    void firstProbeRunsOneIntervalAfterStart() {
        scheduler.runUntil(10.0);
        s2.crash();
        monitor.start();

        scheduler.runUntil(10.4);
        assertTrue(events.isEmpty());
        scheduler.runUntil(10.5);
        assertEquals(10.5, events.get(0).time());
    }

    @Test
    void customIntervalChangesHowOftenBackendsAreProbed() {
        PollingHealthMonitor slow = new PollingHealthMonitor(List.of(s1), bus, scheduler, 2.0);
        slow.start();

        scheduler.runUntil(10.0);

        assertEquals(5 * 2, slow.messagesExchanged());
    }

    @Test
    void stoppedMonitorProbesAndPublishesNothing() {
        monitor.start();
        scheduler.runUntil(1.0);
        long before = monitor.messagesExchanged();
        monitor.stop();
        s2.crash();

        scheduler.runUntil(5.0);

        assertTrue(events.isEmpty());
        assertEquals(before, monitor.messagesExchanged());
        assertEquals(HealthStatus.HEALTHY, s2.status());
    }

    @Test
    void stoppingFromASubscriberEndsTheCurrentRound() {
        // A synchronous subscriber stops the monitor on the first DOWN event.
        bus.subscribe(HealthEvent.class, event -> monitor.stop());
        s1.crash();
        s2.crash();
        monitor.start();

        scheduler.runUntil(5.0);

        assertEquals(1, events.size());
        assertEquals("S1", events.get(0).backend());
        assertEquals(HealthStatus.HEALTHY, s2.status());
        assertEquals(2, monitor.messagesExchanged());
    }

    @Test
    void stillSlowDegradedBackendPublishesNothing() {
        // The steps DEGRADED -> HEALTHY -> DEGRADED of one probe are not a change.
        monitor.start();
        scheduler.schedule(5.1, () -> s2.setSlowdownFactor(1.67));

        scheduler.runUntil(20.0);

        assertEquals(1, events.size());
        assertEquals(HealthStatus.DEGRADED, s2.status());
    }

    @Test
    void stopAfterTheFirstOfTwoStepsPublishesNoSecondEvent() {
        // A slow server at the end of slow start publishes RECOVERING -> HEALTHY first.
        bus.subscribe(HealthEvent.class, event -> {
            if (event.from() == HealthStatus.RECOVERING) {
                monitor.stop();
            }
        });
        monitor.start();
        scheduler.schedule(30.1, s2::crash);
        scheduler.schedule(60.1, s2::restart);
        scheduler.schedule(60.2, () -> s2.setSlowdownFactor(2.0));

        scheduler.runUntil(75.0);

        assertEquals(new HealthEvent("S2", HealthStatus.RECOVERING, HealthStatus.HEALTHY, 70.5),
                events.get(events.size() - 1));
    }

    @Test
    void startingTwiceIsAnError() {
        monitor.start();

        assertThrows(IllegalStateException.class, monitor::start);
    }

    @Test
    void invalidArgumentsAreRejected() {
        assertThrows(NullPointerException.class, () -> new PollingHealthMonitor(null, bus, scheduler));
        assertThrows(NullPointerException.class, () -> new PollingHealthMonitor(List.of(s1), null, scheduler));
        assertThrows(NullPointerException.class, () -> new PollingHealthMonitor(List.of(s1), bus, null));
        for (double interval : new double[] {0.0, -1.0, Double.NaN, Double.POSITIVE_INFINITY}) {
            assertThrows(IllegalArgumentException.class,
                    () -> new PollingHealthMonitor(List.of(s1), bus, scheduler, interval));
        }
    }


    @Test
    void slowdownMakesTheBackendDegradedOnce() {
        // UC-03 2a
        monitor.start();
        scheduler.schedule(5.1, () -> s2.setSlowdownFactor(1.67));

        scheduler.runUntil(8.0);

        assertEquals(List.of(new HealthEvent("S2", HealthStatus.HEALTHY, HealthStatus.DEGRADED, 5.5)), events);
        assertEquals(0.5, s2.admissionFactor());
    }

    @Test
    void normalSpeedMakesADegradedBackendHealthyAgain() {
        // UC-03 2c
        monitor.start();
        scheduler.schedule(5.1, () -> s2.setSlowdownFactor(1.67));
        scheduler.schedule(10.1, s2::restart);

        scheduler.runUntil(12.0);

        assertEquals(List.of(
                new HealthEvent("S2", HealthStatus.HEALTHY, HealthStatus.DEGRADED, 5.5),
                new HealthEvent("S2", HealthStatus.DEGRADED, HealthStatus.HEALTHY, 10.5)), events);
    }

    @Test
    void restartedBackendRecoversWithSlowStartAndThenBecomesHealthy() {
        // UC-03.1 R1, R3, R4
        monitor.start();
        scheduler.schedule(30.1, s2::crash);
        scheduler.schedule(60.1, s2::restart);

        scheduler.runUntil(65.5);
        assertEquals(HealthStatus.RECOVERING, s2.status());
        assertEquals(0.55, s2.admissionFactor(), 1e-9);

        scheduler.runUntil(72.0);
        assertEquals(List.of(
                new HealthEvent("S2", HealthStatus.HEALTHY, HealthStatus.DOWN, 30.5),
                new HealthEvent("S2", HealthStatus.DOWN, HealthStatus.RECOVERING, 60.5),
                new HealthEvent("S2", HealthStatus.RECOVERING, HealthStatus.HEALTHY, 70.5)), events);
    }

    @Test
    void crashDuringRecoveryMakesTheBackendDownAgain() {
        // UC-03.1 R3a
        monitor.start();
        scheduler.schedule(30.1, s2::crash);
        scheduler.schedule(60.1, s2::restart);
        scheduler.schedule(62.1, s2::crash);

        scheduler.runUntil(63.0);

        assertEquals(new HealthEvent("S2", HealthStatus.RECOVERING, HealthStatus.DOWN, 62.5),
                events.get(events.size() - 1));
        assertEquals(HealthStatus.DOWN, s2.status());
    }

    @Test
    void slowBackendStillLeavesDownAndRecoveringStates() {
        // Design decision in the monitor: success and slowdown are both reported.
        monitor.start();
        scheduler.schedule(30.1, s2::crash);
        scheduler.schedule(60.1, s2::restart);
        scheduler.schedule(60.2, () -> s2.setSlowdownFactor(2.0));

        scheduler.runUntil(71.0);

        assertEquals(List.of(
                new HealthEvent("S2", HealthStatus.HEALTHY, HealthStatus.DOWN, 30.5),
                new HealthEvent("S2", HealthStatus.DOWN, HealthStatus.RECOVERING, 60.5),
                // SRS Figure 5.2 has no RECOVERING -> DEGRADED: two steps at the same time.
                new HealthEvent("S2", HealthStatus.RECOVERING, HealthStatus.HEALTHY, 70.5),
                new HealthEvent("S2", HealthStatus.HEALTHY, HealthStatus.DEGRADED, 70.5)), events);
    }

}