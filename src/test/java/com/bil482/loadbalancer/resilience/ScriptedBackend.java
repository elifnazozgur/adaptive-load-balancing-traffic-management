package com.bil482.loadbalancer.resilience;

import com.bil482.loadbalancer.core.Outcome;
import com.bil482.loadbalancer.core.Request;
import com.bil482.loadbalancer.core.Response;
import com.bil482.loadbalancer.core.ResponseCallback;
import com.bil482.loadbalancer.core.SimulationScheduler;
import com.bil482.loadbalancer.server.Backend;
import com.bil482.loadbalancer.server.state.HealthStatus;
import java.util.ArrayList;
import java.util.List;

/**
 * Backend for proxy tests. It answers every request at once with the configured outcome,
 * or keeps the request when holding is on, so the test can complete it later.
 */
final class ScriptedBackend implements Backend {
    private final SimulationScheduler scheduler;
    private final List<Request> received = new ArrayList<>();
    private final List<Held> held = new ArrayList<>();
    private Outcome outcome = Outcome.SUCCESS;
    private boolean holding;
    private HealthStatus status = HealthStatus.HEALTHY;
    private boolean acceptsTraffic = true;
    private double admissionFactor = 1.0;

    ScriptedBackend(SimulationScheduler scheduler) {
        this.scheduler = scheduler;
    }

    void answerWith(Outcome next) {
        outcome = next;
        holding = false;
    }

    void observe(HealthStatus newStatus, boolean accepts, double factor) {
        status = newStatus;
        acceptsTraffic = accepts;
        admissionFactor = factor;
    }

    void hold() {
        holding = true;
    }

    /** Completes the oldest held request now with {@code result}. */
    void completeHeld(Outcome result) {
        Held first = held.remove(0);
        first.callback().onComplete(new Response(first.request(), result, id(), scheduler.now()));
    }

    List<Request> received() {
        return received;
    }

    @Override
    public void handle(Request request, ResponseCallback callback) {
        received.add(request);
        if (holding) {
            held.add(new Held(request, callback));
            return;
        }
        callback.onComplete(new Response(request, outcome, id(), scheduler.now()));
    }

    @Override
    public String id() {
        return "S1";
    }

    @Override
    public int weight() {
        return 3;
    }

    @Override
    public int capacity() {
        return 50;
    }

    @Override
    public int activeConnections() {
        return held.size();
    }

    @Override
    public HealthStatus status() {
        return status;
    }

    @Override
    public boolean acceptsTraffic() {
        return acceptsTraffic;
    }

    @Override
    public double admissionFactor() {
        return admissionFactor;
    }

    private record Held(Request request, ResponseCallback callback) {
    }
}
