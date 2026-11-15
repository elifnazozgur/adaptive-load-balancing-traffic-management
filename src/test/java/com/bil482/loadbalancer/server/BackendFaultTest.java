package com.bil482.loadbalancer.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bil482.loadbalancer.core.Outcome;
import com.bil482.loadbalancer.core.Request;
import com.bil482.loadbalancer.core.Response;
import com.bil482.loadbalancer.engine.EventScheduler;
import com.bil482.loadbalancer.engine.SimulationClock;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class BackendFaultTest {
    private final EventScheduler scheduler = new EventScheduler(new SimulationClock());
    private final BackendServer server = new BackendServer(new ServerConfig("S1", 2, 1), scheduler);
    private final List<Response> responses = new ArrayList<>();

    @Test
    void crashFailsServingQueuedAndNewRequestsImmediatelyExactlyOnce() {
        server.handle(request("serving", 4), responses::add);
        server.handle(request("queued", 2), responses::add);
        scheduler.runUntil(1);
        server.crash();
        server.crash();
        server.handle(request("new", 1), responses::add);

        assertEquals(OperatingCondition.CRASHED, server.condition());
        assertFalse(server.probe());
        assertEquals(0, server.activeConnections());
        assertEquals(List.of("serving", "queued", "new"),
                responses.stream().map(r -> r.request().id()).toList());
        assertTrue(responses.stream().allMatch(r -> r.outcome() == Outcome.FAILED
                && r.completionTime() == 1 && r.servedBy().equals("S1")));
        scheduler.runUntil(10);
        assertEquals(3, responses.size());
    }

    @Test
    void staleCompletionCannotCompleteOrRemoveWorkAfterRestart() {
        server.handle(request("old", 2), responses::add);
        scheduler.runUntil(0.5);
        server.crash();
        server.restart();
        server.handle(request("new", 4), responses::add);
        scheduler.runUntil(1);
        assertEquals(1, server.activeConnections());
        assertEquals(1, responses.size());
        scheduler.runUntil(2.5);
        assertEquals(List.of(Outcome.FAILED, Outcome.SUCCESS),
                responses.stream().map(Response::outcome).toList());
        assertEquals(0, server.activeConnections());
        assertTrue(server.probe());
    }

    @Test
    void slowdownScalesServiceAndDoesNotRewriteAlreadyAcceptedWork() {
        assertEquals(OperatingCondition.OPERATIONAL, server.condition());
        assertEquals(1, server.slowdownFactor());
        server.handle(request("normal", 2), responses::add);
        server.setSlowdownFactor(3);
        server.handle(request("slow", 2), responses::add);
        assertEquals(OperatingCondition.DEGRADED, server.condition());
        assertTrue(server.probe());
        server.setSlowdownFactor(1);
        server.handle(request("normal-again", 2), responses::add);
        scheduler.runUntil(5);
        assertEquals(List.of(1.0, 4.0, 5.0), responses.stream().map(Response::completionTime).toList());
        assertEquals(OperatingCondition.OPERATIONAL, server.condition());
    }

    @Test
    void invalidSlowdownsDoNotChangeConditionAndOverflowDoesNotAdmitWork() {
        for (double value : new double[]{0, -1, 0.5, Double.NaN, Double.POSITIVE_INFINITY}) {
            assertThrows(IllegalArgumentException.class, () -> server.setSlowdownFactor(value));
        }
        assertEquals(1, server.slowdownFactor());
        server.setSlowdownFactor(Double.MAX_VALUE);
        assertThrows(IllegalArgumentException.class,
                () -> server.handle(request("overflow", 4), responses::add));
        assertEquals(0, server.activeConnections());
        server.crash();
        server.setSlowdownFactor(2);
        assertFalse(server.probe());
        server.restart();
        assertEquals(OperatingCondition.OPERATIONAL, server.condition());
        assertEquals(1, server.slowdownFactor());
    }

    @Test
    void crashNotifiesAllRequestsEvenWhenCallbacksThrow() {
        RuntimeException failure = new RuntimeException("first");
        RuntimeException second = new RuntimeException("second");
        server.handle(request("first", 2), r -> { throw failure; });
        server.handle(request("second", 2), r -> { throw second; });
        server.handle(request("last", 2), responses::add);
        assertSame(failure, assertThrows(RuntimeException.class, server::crash));
        assertEquals(List.of(second), List.of(failure.getSuppressed()));
        assertEquals(1, responses.size());
        assertEquals(0, server.activeConnections());
        scheduler.runUntil(10);
        assertEquals(1, responses.size());
    }

    @Test
    void crashCallbackCanRestartWithoutLosingNewlySubmittedWork() {
        server.handle(request("first", 2), r -> {
            responses.add(r);
            server.restart();
            server.handle(request("reentrant", 4), responses::add);
        });
        server.handle(request("queued", 2), responses::add);
        server.crash();
        assertEquals(1, server.activeConnections());
        scheduler.runUntil(2);
        assertEquals(List.of("first", "queued", "reentrant"),
                responses.stream().map(r -> r.request().id()).toList());
        assertEquals(Outcome.SUCCESS, responses.get(2).outcome());
    }

    private Request request(String id, double cost) {
        return new Request(id, scheduler.now(), 1, cost);
    }
}
