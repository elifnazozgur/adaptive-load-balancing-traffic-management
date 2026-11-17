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
}