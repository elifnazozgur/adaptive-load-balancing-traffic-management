package com.bil482.loadbalancer.server;

import com.bil482.loadbalancer.core.Outcome;
import com.bil482.loadbalancer.core.Request;
import com.bil482.loadbalancer.core.Response;
import com.bil482.loadbalancer.core.ResponseCallback;
import com.bil482.loadbalancer.core.SimulationScheduler;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Objects;

/**
 * Single-server FIFO model (SDD §6.2 C3, SRS CO-7 and §5.5.1).
 * One request is served at a time and at most {@value #QUEUE_LIMIT} more wait.
 * Active connections include both the serving request and waiting requests.
 *
 * <p>This implementation is always healthy, as required by issue #12. Its slowdown
 * factor is one, so service duration is {@code cost / capacity} seconds, the healthy
 * case of {@code cost * slowdown / capacity}. Fault injection and health transitions
 * are introduced by the later fault-tolerance use cases.</p>
 *
 * <p>Design pattern: Proxy (RealSubject role). This class supplies the real service
 * behind the {@link Backend} subject; see that interface for intent, motivation,
 * improvement and the caller-change metric. Scheduling is injected through a
 * core port, so this domain model does not depend on an engine implementation.</p>
 */
public final class BackendServer implements Backend {
    public static final int QUEUE_LIMIT = 100;

    private final ServerConfig config;
    private final SimulationScheduler scheduler;
    private final Deque<PendingRequest> waiting = new ArrayDeque<>();
    private PendingRequest inService;

    public BackendServer(ServerConfig config, SimulationScheduler scheduler) {
        this.config = Objects.requireNonNull(config, "config");
        this.scheduler = Objects.requireNonNull(scheduler, "scheduler");
    }

    @Override
    public String id() {
        return config.id();
    }

    @Override
    public int weight() {
        return config.weight();
    }

    @Override
    public int capacity() {
        return config.capacity();
    }

    @Override
    public int activeConnections() {
        return waiting.size() + (inService == null ? 0 : 1);
    }

    /**
     * Queues or serves the request, or reports a full queue immediately as an outcome.
     *
     * @throws IllegalArgumentException if the request has not arrived yet, or its
     *         projected completion time cannot be represented as a finite double
     */
    @Override
    public void handle(Request request, ResponseCallback callback) {
        Objects.requireNonNull(request, "request");
        Objects.requireNonNull(callback, "callback");
        if (request.arrivalTime() > scheduler.now()) {
            throw new IllegalArgumentException("request arrivalTime must be <= current simulation time");
        }
        if (inService != null && waiting.size() == QUEUE_LIMIT) {
            callback.onComplete(new Response(request, Outcome.REJECTED_QUEUE_FULL, id(), scheduler.now()));
            return;
        }

        PendingRequest tail = waiting.peekLast();
        double startTime = tail != null ? tail.completionTime()
                : inService != null ? inService.completionTime() : scheduler.now();
        double completionTime = startTime + request.cost() / capacity();
        if (!Double.isFinite(completionTime)) {
            throw new IllegalArgumentException("request would require a non-finite completion time");
        }
        PendingRequest pending = new PendingRequest(request, callback, completionTime);

        // UC-01 step 5: accepted requests join the backend's FIFO service model.
        if (inService == null) {
            start(pending);
        } else {
            waiting.addLast(pending);
        }
    }

    private void start(PendingRequest pending) {
        scheduler.schedule(pending.completionTime(), () -> complete(pending));
        inService = pending;
    }

    private void complete(PendingRequest completed) {
        inService = null;
        PendingRequest next = waiting.pollFirst();
        if (next != null) {
            start(next);
        }
        // Release the completed connection and preserve FIFO before calling user code.
        // A callback may submit another request or throw; neither must strand the queue.
        completed.callback().onComplete(new Response(
                completed.request(), Outcome.SUCCESS, id(), scheduler.now()));
    }

    private record PendingRequest(Request request, ResponseCallback callback, double completionTime) {
    }
}
