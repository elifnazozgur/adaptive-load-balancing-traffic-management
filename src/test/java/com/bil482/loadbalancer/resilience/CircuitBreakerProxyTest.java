package com.bil482.loadbalancer.resilience;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bil482.loadbalancer.core.Outcome;
import com.bil482.loadbalancer.core.Request;
import com.bil482.loadbalancer.core.Response;
import com.bil482.loadbalancer.engine.EventScheduler;
import com.bil482.loadbalancer.engine.SimulationClock;
import com.bil482.loadbalancer.server.Backend;
import com.bil482.loadbalancer.server.state.HealthStatus;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class CircuitBreakerProxyTest {
    private final EventScheduler scheduler = new EventScheduler(new SimulationClock());
    private final ScriptedBackend server = new ScriptedBackend(scheduler);
    private final CircuitBreakerProxy proxy =
            new CircuitBreakerProxy(server, CircuitBreakerConfig.DEFAULT, scheduler);
    private final List<Response> responses = new ArrayList<>();
    private int sent;

    private Response send() {
        Request request = new Request("r" + ++sent, scheduler.now(), 1, 1.0);
        proxy.handle(request, responses::add);
        return responses.get(responses.size() - 1);
    }

    private void failTimes(int count) {
        server.answerWith(Outcome.FAILED);
        for (int i = 0; i < count; i++) {
            send();
        }
    }

    @Test
    void constructorArgumentsAreRequired() {
        assertAll(
                () -> assertThrows(NullPointerException.class,
                        () -> new CircuitBreakerProxy(null, CircuitBreakerConfig.DEFAULT, scheduler)),
                () -> assertThrows(NullPointerException.class,
                        () -> new CircuitBreakerProxy(server, null, scheduler)),
                () -> assertThrows(NullPointerException.class,
                        () -> new CircuitBreakerProxy(server, CircuitBreakerConfig.DEFAULT, null)));
    }

    @Test
    void routingPropertiesComeFromTheWrappedBackend() {
        Backend backend = proxy;
        server.hold();
        proxy.handle(new Request("r1", 0.0, 1, 1.0), responses::add);

        assertAll(
                () -> assertEquals("S1", backend.id()),
                () -> assertEquals(3, backend.weight()),
                () -> assertEquals(50, backend.capacity()),
                () -> assertEquals(1, backend.activeConnections()));
    }

    @Test
    void observedHealthComesFromTheWrappedBackend() {
        Backend backend = proxy;
        server.observe(HealthStatus.RECOVERING, true, 0.4);

        assertAll(
                () -> assertEquals(HealthStatus.RECOVERING, backend.status()),
                () -> assertTrue(backend.acceptsTraffic()),
                () -> assertEquals(0.4, backend.admissionFactor()));
    }

    @Test
    void openCircuitIsNotACandidateUntilTheCoolDownEnds() {
        assertTrue(proxy.acceptsTraffic());
        failTimes(5);
        assertFalse(proxy.acceptsTraffic(), "UC-01 step 2: OPEN circuit is left out");

        scheduler.runUntil(2.0);
        assertEquals(CircuitStatus.HALF_OPEN, proxy.circuitStatus());
        assertTrue(proxy.acceptsTraffic(), "HALF_OPEN admits the trial request");

        server.hold();
        proxy.handle(new Request("trial", scheduler.now(), 1, 1.0), responses::add);
        assertFalse(proxy.acceptsTraffic(), "no candidate while the trial is in flight");

        server.completeHeld(Outcome.SUCCESS);
        assertEquals(CircuitStatus.CLOSED, proxy.circuitStatus());
        assertTrue(proxy.acceptsTraffic());
    }

    @Test
    void healthThatRefusesTrafficWinsOverAClosedCircuit() {
        server.observe(HealthStatus.DOWN, false, 0.0);
        assertEquals(CircuitStatus.CLOSED, proxy.circuitStatus());
        assertFalse(proxy.acceptsTraffic());
    }

    @Test
    void askingForCandidacyDoesNotUseTheTrialPermit() {
        failTimes(5);
        scheduler.runUntil(2.0);
        for (int i = 0; i < 3; i++) {
            assertTrue(proxy.acceptsTraffic());
        }
        server.answerWith(Outcome.SUCCESS);
        assertEquals(Outcome.SUCCESS, send().outcome());
    }

    @Test
    void closedCircuitForwardsAndReturnsTheBackendResponseUnchanged() {
        server.hold();
        Request request = new Request("r1", 0.0, 1, 1.0);
        List<Response> received = new ArrayList<>();
        proxy.handle(request, received::add);

        server.completeHeld(Outcome.SUCCESS);

        assertEquals(1, received.size());
        assertSame(request, received.get(0).request());
        assertEquals(Outcome.SUCCESS, received.get(0).outcome());
        assertEquals(CircuitStatus.CLOSED, proxy.circuitStatus());
    }

    @Test
    void fifthConsecutiveFailureOpensAndNextRequestIsNotForwarded() {
        failTimes(4);
        assertEquals(CircuitStatus.CLOSED, proxy.circuitStatus());

        failTimes(1);
        assertEquals(CircuitStatus.OPEN, proxy.circuitStatus());

        Response rejected = send();
        assertAll(
                () -> assertEquals(Outcome.REJECTED_CIRCUIT_OPEN, rejected.outcome()),
                () -> assertNull(rejected.servedBy()),
                () -> assertEquals(5, server.received().size()));
    }

    @Test
    void queueFullIsNeutralAndDoesNotBreakTheFailureStreak() {
        failTimes(4);
        server.answerWith(Outcome.REJECTED_QUEUE_FULL);
        for (int i = 0; i < 10; i++) {
            send();
        }
        assertEquals(CircuitStatus.CLOSED, proxy.circuitStatus());

        failTimes(1);
        assertEquals(CircuitStatus.OPEN, proxy.circuitStatus());
    }

    @Test
    void timeoutFromTheBackendIsNotCounted() {
        server.answerWith(Outcome.TIMEOUT);
        for (int i = 0; i < 10; i++) {
            send();
        }

        assertEquals(CircuitStatus.CLOSED, proxy.circuitStatus());
    }

    @Test
    void statusTurnsHalfOpenAfterTheCoolDownWithoutAnyRequest() {
        failTimes(5);

        scheduler.runUntil(1.999);
        assertEquals(CircuitStatus.OPEN, proxy.circuitStatus());
        scheduler.runUntil(2.0);
        assertEquals(CircuitStatus.HALF_OPEN, proxy.circuitStatus());
    }

    @Test
    void halfOpenForwardsOneTrialAndItsSuccessClosesTheCircuit() {
        failTimes(5);
        scheduler.runUntil(2.0);
        server.hold();

        send();
        Response second = send();
        assertEquals(Outcome.REJECTED_CIRCUIT_OPEN, second.outcome());
        assertEquals(6, server.received().size());

        server.completeHeld(Outcome.SUCCESS);
        assertEquals(CircuitStatus.CLOSED, proxy.circuitStatus());
    }

    @Test
    void failedTrialReopensTheCircuitForAnotherCoolDown() {
        failTimes(5);
        scheduler.runUntil(3.0);

        failTimes(1);

        assertEquals(CircuitStatus.OPEN, proxy.circuitStatus());
        scheduler.runUntil(4.999);
        assertEquals(CircuitStatus.OPEN, proxy.circuitStatus());
        scheduler.runUntil(5.0);
        assertEquals(CircuitStatus.HALF_OPEN, proxy.circuitStatus());
    }

    @Test
    void lateSuccessFromBeforeTheCircuitOpenedDoesNotCloseIt() {
        server.hold();
        Request early = new Request("early", 0.0, 1, 1.0);
        List<Response> earlyResponses = new ArrayList<>();
        proxy.handle(early, earlyResponses::add);
        failTimes(5);
        scheduler.runUntil(2.0);
        assertEquals(CircuitStatus.HALF_OPEN, proxy.circuitStatus());

        server.completeHeld(Outcome.SUCCESS);

        assertEquals(Outcome.SUCCESS, earlyResponses.get(0).outcome());
        assertEquals(CircuitStatus.HALF_OPEN, proxy.circuitStatus());
    }

    @Test
    void resetClosesAnOpenCircuitAndForwardsAgain() {
        failTimes(5);
        assertEquals(CircuitStatus.OPEN, proxy.circuitStatus());

        proxy.reset();

        assertEquals(CircuitStatus.CLOSED, proxy.circuitStatus());
        server.answerWith(Outcome.SUCCESS);
        assertEquals(Outcome.SUCCESS, send().outcome());
        assertEquals(6, server.received().size());
    }

    @Test
    void resetStartsANewFailureCount() {
        failTimes(4);

        proxy.reset();
        failTimes(4);

        assertEquals(CircuitStatus.CLOSED, proxy.circuitStatus());
    }
}
