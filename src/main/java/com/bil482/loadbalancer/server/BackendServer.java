package com.bil482.loadbalancer.server;

import com.bil482.loadbalancer.core.Outcome;
import com.bil482.loadbalancer.core.Request;
import com.bil482.loadbalancer.core.Response;
import com.bil482.loadbalancer.core.ResponseCallback;
import com.bil482.loadbalancer.core.SimulationScheduler;
import com.bil482.loadbalancer.server.state.HealthStatus;
import com.bil482.loadbalancer.server.state.HealthyState;
import com.bil482.loadbalancer.server.state.ServerState;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Objects;

/**
 * Single-server FIFO model (SDD §6.2 C3, SRS CO-7 and §5.5.1).
 * One request is served at a time and at most {@value #QUEUE_LIMIT} more wait.
 * Active connections include both the serving request and waiting requests.
 *
 * <p>Fault injection changes the actual operating condition independently of observed
 * health (SRS §5.6). Service duration is {@code cost * slowdown / capacity}; each
 * accepted request retains the duration calculated on admission. A crash fails all
 * outstanding requests immediately and invalidates their scheduled completions.</p>
 *
 * <p>Design pattern: Proxy (RealSubject role). This class supplies the real service
 * behind the {@link Backend} subject (SRS UC-01 step 5); see that interface for intent, motivation,
 * improvement and the caller-change metric. Scheduling is injected through a
 * core port, so this domain model does not depend on an engine implementation.</p>
 *
 * <p>Pattern: State (Context). Intent: delegate observed health to ServerState.
 * Motivation: fault injection (UC-05) and monitoring (UC-03) must remain independent. Improvement:
 * no health-transition switch is needed here. Metric: crash/restart/degrade change zero
 * observed states; transitions are tested against SRS Figure 5.2.</p>
 */
public final class BackendServer implements Backend {
    public static final int QUEUE_LIMIT = 100;

    private final ServerConfig config;
    private final SimulationScheduler scheduler;
    private final Deque<PendingRequest> waiting = new ArrayDeque<>();
    private PendingRequest inService;
    private OperatingCondition condition = OperatingCondition.OPERATIONAL;
    private double slowdownFactor = 1.0;
    private ServerState state = new HealthyState();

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

    public OperatingCondition condition() {
        return condition;
    }

    public ServerState state() {
        return state;
    }

    @Override
    public HealthStatus status() {
        return state.status();
    }

    @Override
    public boolean acceptsTraffic() {
        return state.acceptsTraffic(scheduler.now());
    }

    @Override
    public double admissionFactor() {
        return state.admissionFactor(scheduler.now());
    }

    /** Applies a monitor's transition and returns the old status for its HealthEvent. */
    public HealthStatus changeState(ServerState next) {
        Objects.requireNonNull(next, "state").admissionFactor(scheduler.now());
        HealthStatus previous = state.status();
        state = next;
        return previous;
    }

    public double slowdownFactor() {
        return slowdownFactor;
    }

    /** A crashed backend refuses a probe immediately (UC-03 step 2). */
    public boolean probe() {
        return condition != OperatingCondition.CRASHED;
    }

    /**
     * UC-05 step 3: crash immediately, failing both service and waiting requests.
     * State is cleared before callbacks, so a callback can safely restart this backend.
     * Callback exceptions propagate after every detached request has been notified.
     */
    public void crash() {
        if (condition == OperatingCondition.CRASHED) {
            return;
        }
        condition = OperatingCondition.CRASHED;
        Deque<PendingRequest> failed = new ArrayDeque<>();
        if (inService != null) {
            failed.addLast(inService);
        }
        failed.addAll(waiting);
        inService = null;
        waiting.clear();
        Throwable firstFailure = null;
        for (PendingRequest pending : failed) {
            try {
                pending.callback().onComplete(new Response(
                        pending.request(), Outcome.FAILED, id(), scheduler.now()));
            } catch (RuntimeException | Error exception) {
                if (firstFailure == null) {
                    firstFailure = exception;
                } else if (firstFailure != exception) {
                    firstFailure.addSuppressed(exception);
                }
            }
        }
        if (firstFailure instanceof RuntimeException exception) {
            throw exception;
        }
        if (firstFailure instanceof Error error) {
            throw error;
        }
    }

    /** UC-05 step 3: restore normal service; observed health is changed only by monitoring. */
    public void restart() {
        slowdownFactor = 1.0;
        condition = OperatingCondition.OPERATIONAL;
    }

    /**
     * Sets the multiplier for subsequently admitted work; one restores normal speed.
     * A crash remains in effect until {@link #restart()} is called.
     */
    public void setSlowdownFactor(double factor) {
        if (!Double.isFinite(factor) || factor < 1.0) {
            throw new IllegalArgumentException("slowdown factor must be finite and >= 1");
        }
        slowdownFactor = factor;
        if (condition != OperatingCondition.CRASHED) {
            // UC-05 step 3: degrade actual capacity without publishing observed health.
            condition = factor == 1.0 ? OperatingCondition.OPERATIONAL : OperatingCondition.DEGRADED;
        }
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
        if (condition == OperatingCondition.CRASHED) {
            // UC-01 alternative 5b: refusal counts as a failure for retries and the circuit.
            callback.onComplete(new Response(request, Outcome.FAILED, id(), scheduler.now()));
            return;
        }
        if (inService != null && waiting.size() == QUEUE_LIMIT) {
            callback.onComplete(new Response(request, Outcome.REJECTED_QUEUE_FULL, id(), scheduler.now()));
            return;
        }

        PendingRequest tail = waiting.peekLast();
        double startTime = tail != null ? tail.completionTime()
                : inService != null ? inService.completionTime() : scheduler.now();
        double completionTime = startTime + request.cost() / capacity() * slowdownFactor;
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
        if (inService != completed) {
            // No scheduler cancellation is needed: a crash detached this request.
            return;
        }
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
