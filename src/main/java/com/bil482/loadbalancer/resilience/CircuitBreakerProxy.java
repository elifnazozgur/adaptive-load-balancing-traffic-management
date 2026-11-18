package com.bil482.loadbalancer.resilience;

import com.bil482.loadbalancer.core.Outcome;
import com.bil482.loadbalancer.core.Request;
import com.bil482.loadbalancer.core.Response;
import com.bil482.loadbalancer.core.ResponseCallback;
import com.bil482.loadbalancer.core.SimulationScheduler;
import com.bil482.loadbalancer.server.Backend;
import com.bil482.loadbalancer.server.state.HealthStatus;
import java.util.Objects;

/**
 * Circuit breaker in front of one backend (SRS PF-4, Figure 5.3; Architecture C5, ADR-04).
 *
 * <p><b>Design pattern: Proxy</b> (role: Proxy, a protection proxy).
 * <ul>
 *   <li><b>Intent:</b> control access to a backend through an object with the same
 *       interface, so the backend can be protected without its callers knowing.</li>
 *   <li><b>Motivation:</b> a failing backend that the health monitor has not detected yet
 *       keeps receiving requests; after repeated failures it must stop receiving them
 *       (fail fast, UC-01 4a, Pattern Mapping §4.1).</li>
 *   <li><b>Improvement:</b> the load balancer and the strategies still see only
 *       {@link Backend}; the breaker is added by wrapping each server at start-up.</li>
 *   <li><b>Metric:</b> 0 requests reach a backend while its circuit is OPEN (AT-09), and
 *       adding the proxy needs 0 changes in request callers.</li>
 * </ul>
 *
 * <p><b>Design pattern: State</b> (role: Context).
 * <ul>
 *   <li><b>Intent:</b> let the breaker change its behaviour when its internal state
 *       changes, as if it changed its class.</li>
 *   <li><b>Motivation:</b> the same event means different things in each state: a failure
 *       is counted in CLOSED, ignored in OPEN and reopens the circuit in HALF_OPEN
 *       (Pattern Mapping §4.3).</li>
 *   <li><b>Improvement:</b> each state is one small class with its own test, and this
 *       proxy has no conditional on the circuit status.</li>
 *   <li><b>Metric:</b> 0 switch or if statements on {@link CircuitStatus} in this class; a
 *       new circuit state is 1 new class.</li>
 * </ul>
 *
 * <p>Outcome mapping (SRS UC-01): {@code SUCCESS} is a counted success (step 6),
 * {@code FAILED} is a counted failure (5b), and every other outcome, including
 * {@code REJECTED_QUEUE_FULL} (5a), is neutral.
 *
 * <p>Design decision on timeouts: the 2 s request timeout is measured by the load
 * balancer (issue #85), so this proxy never sees it and timeouts are not counted here.
 * This is an open team question; counting them later needs only a new event method.
 *
 * <p>Design decision on late outcomes: an outcome is counted only if the state that
 * admitted the request is still the current state. Requests admitted in one CLOSED period
 * all count, but a request admitted before the circuit opened cannot close it when it
 * completes during HALF_OPEN; only the trial request decides there.
 */
public final class CircuitBreakerProxy implements Backend {
    private final Backend target;
    private final CircuitBreakerConfig config;
    private final SimulationScheduler scheduler;
    private CircuitState state;

    /**
     * Wraps {@code target} with a closed circuit.
     *
     * @param target the real backend (RealSubject)
     * @param config failure threshold and cool-down
     * @param scheduler gives the current simulation time
     */
    public CircuitBreakerProxy(Backend target, CircuitBreakerConfig config, SimulationScheduler scheduler) {
        this.target = Objects.requireNonNull(target, "target");
        this.config = Objects.requireNonNull(config, "config");
        this.scheduler = Objects.requireNonNull(scheduler, "scheduler");
        this.state = new ClosedState(config);
    }

    @Override
    public String id() {
        return target.id();
    }

    @Override
    public int weight() {
        return target.weight();
    }

    @Override
    public int capacity() {
        return target.capacity();
    }

    @Override
    public int activeConnections() {
        return target.activeConnections();
    }

     /**
     * Observed health belongs to the wrapped backend; the circuit status is separate and
     * is read with {@link #circuitStatus()}.
     */
    @Override
    public HealthStatus status() {
        return target.status();
    }

    /**
     * The backend's observed health accepts traffic and its circuit admits a request
     * (SRS UC-01 step 2). This is how the load balancer leaves OPEN circuits out of the
     * candidates while it sees only the {@link Backend} interface (Architecture C5).
     */
    @Override
    public boolean acceptsTraffic() {
        return target.acceptsTraffic() && current().admitsTraffic();
    }

    @Override
    public double admissionFactor() {
        return target.admissionFactor();
    }

    /**
     * Returns the circuit status at the current simulation time. An OPEN circuit whose
     * cool-down has ended is reported as HALF_OPEN even if no request has arrived since.
     */
    public CircuitStatus circuitStatus() {
        return current().status();
    }

    /**
     * Closes the circuit with a fresh failure count (post: {@link CircuitStatus#CLOSED}).
     * Called by the fault-tolerance manager when the backend starts recovering
     * (SRS UC-03.1 R2). Outcomes of requests admitted before the reset are not counted.
     */
    public void reset() {
        state = new ClosedState(config);
    }

    /**
     * Forwards the request if the circuit allows it; otherwise completes it at once with
     * {@link Outcome#REJECTED_CIRCUIT_OPEN}. The callback is called exactly once.
     */
    @Override
    public void handle(Request request, ResponseCallback callback) {
        Objects.requireNonNull(request, "request");
        Objects.requireNonNull(callback, "callback");
        double now = scheduler.now();
        CircuitState admittedBy = current();
        if (!admittedBy.allowsRequest(now)) {
            // UC-01 4a: nothing is forwarded while the circuit is OPEN.
            // Design decision: servedBy is null because the backend never saw the request,
            // so the rejection adds no load or share to it in the metrics.
            callback.onComplete(new Response(request, Outcome.REJECTED_CIRCUIT_OPEN, null, now));
            return;
        }
        // UC-01 step 5: the proxy forwards the request to the backend.
        target.handle(request, response -> {
            record(admittedBy, response);
            callback.onComplete(response);
        });
    }

    private CircuitState current() {
        state = state.refresh(scheduler.now());
        return state;
    }

    private void record(CircuitState admittedBy, Response response) {
        if (state != admittedBy) {
            return; // late outcome, see the class comment
        }
        double time = response.completionTime();
        state = switch (response.outcome()) {
            case SUCCESS -> state.onSuccess(time); // UC-01 step 6
            case FAILED -> state.onFailure(time); // UC-01 5b
            default -> state.onNeutral(time); // UC-01 5a, and timeouts (see class comment)
        };
    }
}
