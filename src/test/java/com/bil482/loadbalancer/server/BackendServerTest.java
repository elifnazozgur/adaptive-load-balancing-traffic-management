package com.bil482.loadbalancer.server;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bil482.loadbalancer.core.Outcome;
import com.bil482.loadbalancer.core.Request;
import com.bil482.loadbalancer.core.Response;
import com.bil482.loadbalancer.engine.EventScheduler;
import com.bil482.loadbalancer.engine.SimulationClock;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class BackendServerTest {
    @Test
    void configurationAndSchedulerAreRequired() {
        EventScheduler scheduler = new EventScheduler(new SimulationClock());

        assertAll(
                () -> assertThrows(NullPointerException.class, () -> new BackendServer(null, scheduler)),
                () -> assertThrows(NullPointerException.class,
                        () -> new BackendServer(new ServerConfig("backend", 1, 1), null)));
    }

    @Test
    void serviceUsesVirtualTimeAndCostDividedByConfiguredCapacity() {
        EventScheduler scheduler = new EventScheduler(new SimulationClock());
        Backend backend = new BackendServer(new ServerConfig("backend-4", 4, 3), scheduler);
        List<Response> responses = new ArrayList<>();
        scheduler.runUntil(2.0);
        Request request = new Request("r1", 2.0, 1, 3.0);

        backend.handle(request, responses::add);
        assertAll(
                () -> assertEquals("backend-4", backend.id()),
                () -> assertEquals(4, backend.capacity()),
                () -> assertEquals(3, backend.weight()),
                () -> assertEquals(1, backend.activeConnections()),
                () -> assertTrue(responses.isEmpty()));

        scheduler.runUntil(2.749);
        assertTrue(responses.isEmpty());
        assertEquals(1, backend.activeConnections());
        scheduler.runUntil(2.75);

        assertEquals(1, responses.size());
        Response response = responses.get(0);
        assertAll(
                () -> assertSame(request, response.request()),
                () -> assertEquals(Outcome.SUCCESS, response.outcome()),
                () -> assertEquals("backend-4", response.servedBy()),
                () -> assertEquals(2.75, response.completionTime()),
                () -> assertEquals(0.75, response.latency()),
                () -> assertEquals(0, backend.activeConnections()));
    }

    @Test
    void queuedRequestsCompleteInFifoOrderWithQueueWaitIncludedInLatency() {
        EventScheduler scheduler = new EventScheduler(new SimulationClock());
        BackendServer server = new BackendServer(new ServerConfig("backend", 2, 1), scheduler);
        List<Response> responses = new ArrayList<>();
        server.handle(new Request("first", 0.0, 1, 4.0), responses::add);
        server.handle(new Request("second", 0.0, 1, 2.0), responses::add);
        server.handle(new Request("third", 0.0, 1, 6.0), responses::add);
        assertEquals(3, server.activeConnections());

        scheduler.runUntil(2.0);
        assertEquals(List.of("first"), responses.stream().map(r -> r.request().id()).toList());
        assertEquals(2, server.activeConnections());
        scheduler.runUntil(3.0);
        assertEquals(List.of("first", "second"), responses.stream().map(r -> r.request().id()).toList());
        assertEquals(1, server.activeConnections());
        scheduler.runUntil(6.0);

        assertEquals(List.of("first", "second", "third"), responses.stream().map(r -> r.request().id()).toList());
        assertEquals(List.of(2.0, 3.0, 6.0), responses.stream().map(Response::completionTime).toList());
        assertEquals(List.of(2.0, 3.0, 6.0), responses.stream().map(Response::latency).toList());
        assertTrue(responses.stream().allMatch(r -> r.outcome() == Outcome.SUCCESS));
        assertEquals(0, server.activeConnections());
    }

    @Test
    void queueAllowsOneInServiceAndOneHundredWaitingThenRejectsImmediatelyExactlyOnce() {
        EventScheduler scheduler = new EventScheduler(new SimulationClock());
        BackendServer server = new BackendServer(new ServerConfig("backend", 1, 1), scheduler);
        List<Response> responses = new ArrayList<>();
        Map<String, Integer> callbackCounts = new HashMap<>();
        for (int index = 0; index < 101; index++) {
            server.handle(new Request("accepted-" + index, 0.0, 1, 1.0), response -> {
                responses.add(response);
                callbackCounts.merge(response.request().id(), 1, Integer::sum);
            });
        }
        assertEquals(101, server.activeConnections());
        assertTrue(responses.isEmpty());
        Request rejected = new Request("rejected", 0.0, 1, 1.0);
        server.handle(rejected, response -> {
            responses.add(response);
            callbackCounts.merge(response.request().id(), 1, Integer::sum);
        });

        assertEquals(1, responses.size());
        Response rejection = responses.get(0);
        assertAll(
                () -> assertSame(rejected, rejection.request()),
                () -> assertEquals(Outcome.REJECTED_QUEUE_FULL, rejection.outcome()),
                () -> assertEquals("backend", rejection.servedBy()),
                () -> assertEquals(0.0, rejection.completionTime()),
                () -> assertEquals(101, server.activeConnections()));

        scheduler.runUntil(101.0);
        scheduler.runUntil(102.0);

        assertEquals(102, responses.size());
        assertEquals(101, responses.stream().filter(r -> r.outcome() == Outcome.SUCCESS).count());
        assertEquals(1, responses.stream().filter(r -> r.outcome() == Outcome.REJECTED_QUEUE_FULL).count());
        assertEquals(102, callbackCounts.size());
        assertTrue(callbackCounts.values().stream().allMatch(count -> count == 1));
        assertEquals(0, server.activeConnections());
    }

    @Test
    void reentrantSubmissionCannotJumpAheadOfAlreadyWaitingRequest() {
        EventScheduler scheduler = new EventScheduler(new SimulationClock());
        BackendServer server = new BackendServer(new ServerConfig("backend", 1, 1), scheduler);
        List<String> completed = new ArrayList<>();
        List<Integer> callbackConnectionCounts = new ArrayList<>();
        server.handle(new Request("first", 0.0, 1, 1.0), response -> {
            completed.add(response.request().id());
            callbackConnectionCounts.add(server.activeConnections());
            server.handle(new Request("reentrant", scheduler.now(), 1, 1.0), next -> {
                completed.add(next.request().id());
                assertEquals(3.0, next.completionTime());
                assertEquals(2.0, next.latency());
            });
        });
        server.handle(new Request("waiting", 0.0, 1, 1.0), response -> {
            completed.add(response.request().id());
            assertEquals(2.0, response.completionTime());
        });

        scheduler.runUntil(1.0);
        assertEquals(List.of(1), callbackConnectionCounts);
        assertEquals(2, server.activeConnections());
        scheduler.runUntil(3.0);

        assertEquals(List.of("first", "waiting", "reentrant"), completed);
        assertEquals(0, server.activeConnections());
    }

    @Test
    void throwingCallbackLeavesNextRequestScheduledAndCompletedRequestRemoved() {
        EventScheduler scheduler = new EventScheduler(new SimulationClock());
        BackendServer server = new BackendServer(new ServerConfig("backend", 1, 1), scheduler);
        List<String> completed = new ArrayList<>();
        RuntimeException failure = new RuntimeException("callback failed");
        server.handle(new Request("first", 0.0, 1, 1.0), response -> {
            completed.add(response.request().id());
            throw failure;
        });
        server.handle(new Request("waiting", 0.0, 1, 1.0), response -> completed.add(response.request().id()));

        assertSame(failure, assertThrows(RuntimeException.class, () -> scheduler.runUntil(3.0)));
        assertEquals(1.0, scheduler.now());
        assertEquals(1, server.activeConnections());
        assertEquals(List.of("first"), completed);

        scheduler.runUntil(3.0);
        assertEquals(List.of("first", "waiting"), completed);
        assertEquals(0, server.activeConnections());

        server.handle(new Request("after-resume", 3.0, 1, 1.0), response -> completed.add(response.request().id()));
        scheduler.runUntil(4.0);
        assertEquals(List.of("first", "waiting", "after-resume"), completed);
        assertEquals(0, server.activeConnections());
    }

    @Test
    void invalidArgumentsOrFutureArrivalDoNotAdmitRequests() {
        EventScheduler scheduler = new EventScheduler(new SimulationClock());
        BackendServer server = new BackendServer(new ServerConfig("backend", 1, 1), scheduler);
        List<Response> responses = new ArrayList<>();

        assertThrows(NullPointerException.class, () -> server.handle(null, responses::add));
        assertThrows(NullPointerException.class,
                () -> server.handle(new Request("no-callback", 0.0, 1, 1.0), null));
        assertThrows(IllegalArgumentException.class,
                () -> server.handle(new Request("future", 1.0, 1, 1.0), responses::add));
        assertEquals(0, server.activeConnections());
        scheduler.runUntil(1.0);
        assertTrue(responses.isEmpty());

        server.handle(new Request("valid", 1.0, 1, 1.0), responses::add);
        scheduler.runUntil(2.0);
        assertEquals(List.of("valid"), responses.stream().map(r -> r.request().id()).toList());
        assertEquals(0, server.activeConnections());
    }

    @Test
    void pastOriginalArrivalIsAcceptedAndLatencyUsesOriginalTime() {
        EventScheduler scheduler = new EventScheduler(new SimulationClock());
        BackendServer server = new BackendServer(new ServerConfig("backend", 4, 1), scheduler);
        List<Response> responses = new ArrayList<>();
        scheduler.runUntil(5.0);

        server.handle(new Request("retry", 2.0, 3, 1.0), responses::add);
        scheduler.runUntil(5.25);

        assertEquals(1, responses.size());
        assertEquals(5.25, responses.get(0).completionTime());
        assertEquals(3.25, responses.get(0).latency());
        assertEquals(3, responses.get(0).request().attempt());
    }

    @Test
    void overflowingIdleCompletionIsRejectedBeforeStateChanges() {
        EventScheduler scheduler = new EventScheduler(new SimulationClock());
        BackendServer server = new BackendServer(new ServerConfig("backend", 1, 1), scheduler);
        List<Response> responses = new ArrayList<>();
        scheduler.runUntil(1.0e308);

        assertThrows(IllegalArgumentException.class,
                () -> server.handle(new Request("overflow", scheduler.now(), 1, Double.MAX_VALUE), responses::add));
        assertEquals(0, server.activeConnections());
        assertTrue(responses.isEmpty());

        server.handle(new Request("valid", scheduler.now(), 1, 1.0e307), responses::add);
        scheduler.runUntil(1.0e308 + 1.0e307);
        assertEquals(List.of("valid"), responses.stream().map(r -> r.request().id()).toList());
        assertEquals(0, server.activeConnections());
    }

    @Test
    void overflowingQueuedCompletionDoesNotOccupyQueueOrDamageCurrentService() {
        EventScheduler scheduler = new EventScheduler(new SimulationClock());
        BackendServer server = new BackendServer(new ServerConfig("backend", 1, 1), scheduler);
        List<Response> responses = new ArrayList<>();
        server.handle(new Request("in-service", 0.0, 1, Double.MAX_VALUE), responses::add);

        assertThrows(IllegalArgumentException.class,
                () -> server.handle(new Request("overflow", 0.0, 1, Double.MAX_VALUE), responses::add));
        assertEquals(1, server.activeConnections());
        scheduler.runUntil(Double.MAX_VALUE);

        assertEquals(List.of("in-service"), responses.stream().map(r -> r.request().id()).toList());
        assertEquals(Double.MAX_VALUE, responses.get(0).completionTime());
        assertEquals(0, server.activeConnections());
    }

    @Test
    void serversSharingSchedulerHaveIndependentServiceQueuesAndConfigurations() {
        EventScheduler scheduler = new EventScheduler(new SimulationClock());
        BackendServer slower = new BackendServer(new ServerConfig("slower", 1, 1), scheduler);
        BackendServer faster = new BackendServer(new ServerConfig("faster", 2, 5), scheduler);
        List<Response> responses = new ArrayList<>();
        slower.handle(new Request("slow-request", 0.0, 1, 4.0), responses::add);
        faster.handle(new Request("fast-request", 0.0, 1, 4.0), responses::add);

        scheduler.runUntil(2.0);
        assertEquals(1, responses.size());
        assertEquals("faster", responses.get(0).servedBy());
        assertEquals(0, faster.activeConnections());
        assertEquals(1, slower.activeConnections());

        scheduler.runUntil(4.0);
        assertEquals(List.of("faster", "slower"), responses.stream().map(Response::servedBy).toList());
        assertEquals(List.of(2.0, 4.0), responses.stream().map(Response::completionTime).toList());
        assertEquals(0, slower.activeConnections());
        assertEquals(0, faster.activeConnections());
    }
}
