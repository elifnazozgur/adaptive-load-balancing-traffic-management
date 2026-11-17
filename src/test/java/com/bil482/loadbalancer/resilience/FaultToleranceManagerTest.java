package com.bil482.loadbalancer.resilience;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bil482.loadbalancer.core.Outcome;
import com.bil482.loadbalancer.core.Request;
import com.bil482.loadbalancer.engine.EventScheduler;
import com.bil482.loadbalancer.engine.SimulationClock;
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


    private static CircuitBreakerProxy openBreaker(EventScheduler scheduler) {
        ScriptedBackend server = new ScriptedBackend(scheduler);
        CircuitBreakerProxy proxy = new CircuitBreakerProxy(server, CircuitBreakerConfig.DEFAULT, scheduler);
        server.answerWith(Outcome.FAILED);
        for (int i = 0; i < 5; i++) {
            proxy.handle(new Request("r" + i, 0.0, 1, 1.0), response -> { });
        }
        return proxy;
    }

    @Test
    void recoveryResetsTheBackendsOpenCircuit() {
        // UC-03.1 R2
        EventScheduler scheduler = new EventScheduler(new SimulationClock());
        CircuitBreakerProxy breaker = openBreaker(scheduler);
        FaultToleranceManager withBreaker = new FaultToleranceManager(List.of(breaker));
        assertEquals(CircuitStatus.OPEN, breaker.circuitStatus());

        withBreaker.onEvent(new HealthEvent("S1", HealthStatus.DOWN, HealthStatus.RECOVERING, 0.5));

        assertEquals(CircuitStatus.CLOSED, breaker.circuitStatus());
    }

    @Test
    void otherTransitionsDoNotResetTheCircuit() {
        EventScheduler scheduler = new EventScheduler(new SimulationClock());
        CircuitBreakerProxy breaker = openBreaker(scheduler);
        FaultToleranceManager withBreaker = new FaultToleranceManager(List.of(breaker));

        withBreaker.onEvent(new HealthEvent("S1", HealthStatus.HEALTHY, HealthStatus.DOWN, 0.5));
        withBreaker.onEvent(new HealthEvent("S1", HealthStatus.RECOVERING, HealthStatus.HEALTHY, 0.5));
        withBreaker.onEvent(new HealthEvent("S1", HealthStatus.HEALTHY, HealthStatus.DEGRADED, 0.5));

        assertEquals(CircuitStatus.OPEN, breaker.circuitStatus());
    }

    @Test
    void recoveryOfABackendWithoutABreakerIsNotAnError() {
        // SRS 5.5.3: runs with the circuit breaker off have no proxies.
        manager.onEvent(new HealthEvent("S2", HealthStatus.DOWN, HealthStatus.RECOVERING, 60.5));

        assertTrue(manager.failovers().isEmpty());
    }

    @Test
    void breakersAreRequiredAndUniquePerBackend() {
        EventScheduler scheduler = new EventScheduler(new SimulationClock());
        CircuitBreakerProxy first = openBreaker(scheduler);
        CircuitBreakerProxy sameId = openBreaker(scheduler);

        assertThrows(NullPointerException.class, () -> new FaultToleranceManager(null));
        assertThrows(IllegalArgumentException.class,
                () -> new FaultToleranceManager(List.of(first, sameId)));
    }
}