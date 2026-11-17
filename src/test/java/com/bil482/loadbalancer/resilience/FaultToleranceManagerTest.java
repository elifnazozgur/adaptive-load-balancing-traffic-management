package com.bil482.loadbalancer.resilience;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bil482.loadbalancer.health.EventBus;
import com.bil482.loadbalancer.health.HealthEvent;
import com.bil482.loadbalancer.server.state.HealthStatus;
import java.util.List;
import org.junit.jupiter.api.Test;

class FaultToleranceManagerTest {

    private final FaultToleranceManager manager = new FaultToleranceManager(List.of());

    @Test
    void logsEveryTransitionToDownInOrder() {
        // UC-03 step 6, including a crash during slow start (UC-03.1 R3a).
        HealthEvent first = new HealthEvent("S2", HealthStatus.HEALTHY, HealthStatus.DOWN, 30.5);
        HealthEvent fromDegraded = new HealthEvent("S1", HealthStatus.DEGRADED, HealthStatus.DOWN, 40.0);
        HealthEvent duringRecovery = new HealthEvent("S2", HealthStatus.RECOVERING, HealthStatus.DOWN, 62.5);

        manager.onEvent(first);
        manager.onEvent(fromDegraded);
        manager.onEvent(duringRecovery);

        assertEquals(List.of(first, fromDegraded, duringRecovery), manager.failovers());
    }

    @Test
    void otherTransitionsAreNotFailovers() {
        manager.onEvent(new HealthEvent("S2", HealthStatus.HEALTHY, HealthStatus.DEGRADED, 5.5));
        manager.onEvent(new HealthEvent("S2", HealthStatus.DOWN, HealthStatus.RECOVERING, 60.5));
        manager.onEvent(new HealthEvent("S2", HealthStatus.RECOVERING, HealthStatus.HEALTHY, 70.5));

        assertTrue(manager.failovers().isEmpty());
    }

    @Test
    void receivesFailoversThroughTheBus() {
        EventBus bus = new EventBus();
        bus.subscribe(HealthEvent.class, manager);
        HealthEvent down = new HealthEvent("S2", HealthStatus.HEALTHY, HealthStatus.DOWN, 30.5);

        bus.publish(down);

        assertEquals(List.of(down), manager.failovers());
    }

    @Test
    void failoverLogCannotBeChangedFromOutside() {
        assertThrows(UnsupportedOperationException.class, () -> manager.failovers().clear());
        assertThrows(NullPointerException.class, () -> manager.onEvent(null));
    }
}