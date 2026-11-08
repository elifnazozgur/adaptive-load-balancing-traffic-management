package com.bil482.loadbalancer.balancer;

import com.bil482.loadbalancer.balancer.strategy.LoadBalancingStrategy;
import com.bil482.loadbalancer.core.Outcome;
import com.bil482.loadbalancer.core.Request;
import com.bil482.loadbalancer.core.RequestHandler;
import com.bil482.loadbalancer.core.Response;
import com.bil482.loadbalancer.core.ResponseCallback;
import com.bil482.loadbalancer.core.SimulationScheduler;
import com.bil482.loadbalancer.health.EventBus;
import com.bil482.loadbalancer.health.EventListener;
import com.bil482.loadbalancer.health.RequestCompletedEvent;
import com.bil482.loadbalancer.health.StrategyChangedEvent;
import com.bil482.loadbalancer.server.Backend;
import com.bil482.loadbalancer.server.ServerRegistry;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Routes every request to a backend chosen by the active strategy (SDD §6.2 C2, SRS PF-1).
 *
 * <p><b>Design pattern: Strategy</b> (role: Context). See {@link LoadBalancingStrategy}
 * for the intent, motivation, improvement and metric of the pattern. The load balancer
 * holds one strategy reference and never checks which algorithm it is.
 *
 * <p><b>Design pattern: Observer</b> (role: publisher); see {@link EventBus}. The load
 * balancer publishes RequestCompletedEvent and StrategyChangedEvent without knowing who
 * listens, so the adaptive strategy and later the metrics collector need no change here.
 *
 * <p>It is also the {@link RequestHandler} that clients call (ADR-03). In PA2 all backends
 * are HEALTHY, so the candidate list is always the whole registry.
 */
public final class LoadBalancer implements RequestHandler {

    private final ServerRegistry registry;
    private final EventBus bus;
    private final SimulationScheduler scheduler;
    private LoadBalancingStrategy strategy;

    /**
     * Creates a load balancer with its first strategy.
     *
     * @param registry  the backends to route to
     * @param strategy  the strategy that is active at the start of the run
     * @param bus       the bus on which completion events are published
     * @param scheduler gives the current simulation time
     */
    public LoadBalancer(ServerRegistry registry, LoadBalancingStrategy strategy,
                        EventBus bus, SimulationScheduler scheduler) {
        this.registry = Objects.requireNonNull(registry, "registry");
        this.strategy = Objects.requireNonNull(strategy, "strategy");
        this.bus = Objects.requireNonNull(bus, "bus");
        this.scheduler = Objects.requireNonNull(scheduler, "scheduler");
    }

    /**
     * Chooses a backend with the active strategy and forwards the request to it.
     * When the request completes, a {@link RequestCompletedEvent} is published and then the
     * callback is called once. If the strategy finds no backend, the request completes at
     * once with {@link Outcome#REJECTED_NO_BACKEND} (ADR-08: failures are values).
     */
    @Override
    public void handle(Request request, ResponseCallback callback) {
        Objects.requireNonNull(request, "request");
        Objects.requireNonNull(callback, "callback");

        // UC-01 step 2: in PA2 every backend is HEALTHY, so all of them are candidates.
        List<Backend> candidates = registry.all();
        // UC-02 step 7: the strategy active at this moment makes the decision.
        Optional<Backend> chosen = strategy.select(request, candidates);
        if (chosen.isEmpty()) {
            complete(new Response(request, Outcome.REJECTED_NO_BACKEND, null, scheduler.now()), callback);
            return;
        }
        // The chosen backend is fixed for this request, so a later switch does not move it.
        chosen.get().handle(request, response -> complete(response, callback));
    }

    /**
     * Replaces the active strategy at the current simulation time (SRS PF-2).
     *
     * <p>The next request uses {@code newStrategy}. Requests already in flight keep the
     * backend chosen for them, because the choice was made when they arrived. If the
     * replaced strategy listens to {@link RequestCompletedEvent}s (the adaptive strategy),
     * it is unsubscribed from the bus. A {@link StrategyChangedEvent} is then published.
     *
     * <p>Selecting the same strategy type again is not an error: the caller passes a fresh
     * instance created by {@code StrategyType}, so the strategy state is reset (UC-02 3a).
     *
     * @param newStrategy the strategy to use from now on
     */
    public void setStrategy(LoadBalancingStrategy newStrategy) {
        Objects.requireNonNull(newStrategy, "newStrategy");
        LoadBalancingStrategy previous = strategy;
        // UC-02 step 4: from here on every new request is routed by the new strategy.
        strategy = newStrategy;
        // UC-02 step 3: the replaced strategy must stop receiving events.
        if (previous != newStrategy && previous instanceof EventListener<?> listener) {
            unsubscribeCompletions(listener);
        }
        // UC-02 step 5: tell every listener which strategy is now active.
        bus.publish(new StrategyChangedEvent(scheduler.now(), previous.name(), newStrategy.name()));
    }

    // Safe: strategies listen only to RequestCompletedEvent (SDD §6.3); unsubscribe compares
    // listeners by identity and returns false if this one was never subscribed.
    @SuppressWarnings("unchecked")
    private void unsubscribeCompletions(EventListener<?> listener) {
        bus.unsubscribe(RequestCompletedEvent.class, (EventListener<RequestCompletedEvent>) listener);
    }

    /** Returns the strategy that routes the next request. */
    public LoadBalancingStrategy strategy() {
        return strategy;
    }

    private void complete(Response response, ResponseCallback callback) {
        bus.publish(new RequestCompletedEvent(
                response.completionTime(), response.servedBy(), response.latency(), response.outcome()));
        callback.onComplete(response);
    }
}
