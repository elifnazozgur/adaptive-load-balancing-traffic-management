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
import com.bil482.loadbalancer.health.HealthEvent;
import com.bil482.loadbalancer.health.RequestCompletedEvent;
import com.bil482.loadbalancer.health.StrategyChangedEvent;
import com.bil482.loadbalancer.server.Backend;
import com.bil482.loadbalancer.server.ServerRegistry;
import com.bil482.loadbalancer.server.state.HealthStatus;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.random.RandomGenerator;

/**
 * Routes every request to a backend chosen by the active strategy (SDD §6.2 C2, SRS PF-1).
 *
 * <p><b>Design pattern: Strategy</b> (role: Context). See {@link LoadBalancingStrategy}
 * for the intent, motivation, improvement and metric of the pattern. The load balancer
 * holds one strategy reference and never checks which algorithm it is.
 *
 * <p><b>Design pattern: Observer</b> (roles: publisher and ConcreteObserver); see
 * {@link EventBus}. The load balancer publishes RequestCompletedEvent and
 * StrategyChangedEvent without knowing who listens, so the adaptive strategy and the
 * metrics collector need no change here. It also subscribes to {@link HealthEvent} to keep
 * its routing pool current (SRS UC-03 step 5; Pattern Mapping, Observer).
 *
 * <p>It is also the {@link RequestHandler} that clients call (ADR-03).
 *
 * <p>Routing pool (SRS UC-03 step 5, UC-03.1; Architecture §9 "pool kept current by
 * HealthEvent"): a HealthEvent to DOWN removes the backend from the pool, and the event
 * that leaves DOWN (to RECOVERING) puts it back.
 *
 * <p>Candidate filtering (SRS UC-01 step 2, Architecture C2): a backend is a candidate when
 * it is in the routing pool and {@link Backend#acceptsTraffic()} is true. The registry holds the circuit-breaker proxies,
 * which report {@code false} while their circuit is OPEN, so the load balancer sees health
 * and circuit state through the {@link Backend} interface only (Architecture C5: "used by
 * C2 only through the Backend interface"). A candidate with admission factor f &lt; 1.0 is
 * kept with probability f, drawn from the seeded routing stream.
 *
 * <p>Design decisions:
 * <ul>
 *   <li>The filter runs for every request, so a backend leaves the routing pool at the
 *       moment its observed health becomes DOWN, which is the moment its HealthEvent is
 *       published (UC-03 step 5). No separate pool copy is kept that could drift.</li>
 *   <li>One random number is drawn per candidate with f &lt; 1.0, in registry order, and
 *       none for backends at full admission, so runs without DEGRADED or RECOVERING
 *       backends use the routing stream exactly as before.</li>
 *   <li>When every backend passes at full admission, the registry's immutable list is
 *       reused instead of allocating a new one (SDD §12.2).</li>
 * </ul>
 */
public final class LoadBalancer implements RequestHandler {

    private final ServerRegistry registry;
    private final EventBus bus;
    private final SimulationScheduler scheduler;
    private final RandomGenerator routingStream;
    private final RetryPolicy retryPolicy;
    private final Set<String> removedFromPool = new HashSet<>();
    private LoadBalancingStrategy strategy;

    /**
     * Creates a load balancer without a routing stream, for runs in which every backend
     * stays at full admission (the PA2 UC-02 run and unit tests).
     *
     * @param registry  the backends to route to
     * @param strategy  the strategy that is active at the start of the run
     * @param bus       the bus on which completion events are published
     * @param scheduler gives the current simulation time
     * @see #LoadBalancer(ServerRegistry, LoadBalancingStrategy, EventBus, SimulationScheduler, RandomGenerator)
     */
    public LoadBalancer(ServerRegistry registry, LoadBalancingStrategy strategy,
                        EventBus bus, SimulationScheduler scheduler) {
        this.registry = Objects.requireNonNull(registry, "registry");
        this.strategy = Objects.requireNonNull(strategy, "strategy");
        this.bus = Objects.requireNonNull(bus, "bus");
        this.scheduler = Objects.requireNonNull(scheduler, "scheduler");
        this.routingStream = null;
        this.retryPolicy = RetryPolicy.NONE;
        bus.subscribe(HealthEvent.class, this::onHealthEvent);
    }

    /**
     * Creates a load balancer with one attempt per request and no timeout.
     *
     * @see #LoadBalancer(ServerRegistry, LoadBalancingStrategy, EventBus, SimulationScheduler,
     *      RandomGenerator, RetryPolicy)
     */
    public LoadBalancer(ServerRegistry registry, LoadBalancingStrategy strategy,
                        EventBus bus, SimulationScheduler scheduler, RandomGenerator routingStream) {
        this(registry, strategy, bus, scheduler, routingStream, RetryPolicy.NONE);
    }

    /**
     * Creates a load balancer with its first strategy.
     *
     * @param registry      the backends to route to, normally wrapped in circuit-breaker proxies
     * @param strategy      the strategy that is active at the start of the run
     * @param bus           the bus on which events are published and HealthEvents received
     * @param scheduler     gives the current simulation time and runs attempt timeouts
     * @param routingStream the run's seeded routing stream, used for admission draws
     *                      (SRS UC-01 step 2, PF-6)
     * @param retryPolicy   retry limit and attempt timeout, normally {@link RetryPolicy#DEFAULT}
     */
    public LoadBalancer(ServerRegistry registry, LoadBalancingStrategy strategy, EventBus bus,
                        SimulationScheduler scheduler, RandomGenerator routingStream, RetryPolicy retryPolicy) {
        this.registry = Objects.requireNonNull(registry, "registry");
        this.strategy = Objects.requireNonNull(strategy, "strategy");
        this.bus = Objects.requireNonNull(bus, "bus");
        this.scheduler = Objects.requireNonNull(scheduler, "scheduler");
        this.routingStream = Objects.requireNonNull(routingStream, "routingStream");
        this.retryPolicy = Objects.requireNonNull(retryPolicy, "retryPolicy");
        bus.subscribe(HealthEvent.class, this::onHealthEvent);
    }

    // UC-03 step 5: a DOWN backend leaves the routing pool; UC-03.1 R1: it returns when it
    // starts recovering. Events of backends outside this registry change nothing.
    private void onHealthEvent(HealthEvent event) {
        if (event.to() == HealthStatus.DOWN) {
            removedFromPool.add(event.backend());
        } else if (event.from() == HealthStatus.DOWN) {
            removedFromPool.remove(event.backend());
        }
    }

    /**
     * Chooses a backend with the active strategy and forwards the request to it, retrying on
     * a different backend when an attempt fails (SRS UC-01). When the request completes, a
     * {@link RequestCompletedEvent} is published and then the callback is called exactly
     * once, for the final outcome only.
     *
     * <ul>
     *   <li>No candidate on the first attempt → {@link Outcome#REJECTED_NO_BACKEND}
     *       (UC-01 2a).</li>
     *   <li>{@code FAILED}, {@code TIMEOUT}, {@code REJECTED_CIRCUIT_OPEN} and
     *       {@code REJECTED_QUEUE_FULL} count as failures for retry (UC-01 4a, 5a, 5b, 6a).
     *       With attempts left, the request is sent at once to a backend it has not tried
     *       yet.</li>
     *   <li>No attempts left, or no untried candidate left → the request ends with the
     *       outcome of its last attempt, for example {@code FAILED} or {@code TIMEOUT}
     *       (UC-01 6b).</li>
     *   <li>An attempt that times out is not cancelled: the backend still serves it and
     *       frees the connection, but its late response is ignored (UC-01 postcondition: no
     *       leaked connection).</li>
     * </ul>
     *
     * @throws IllegalStateException if an admission draw is needed but this load balancer
     *                               was created without a routing stream
     */
    @Override
    public void handle(Request request, ResponseCallback callback) {
        Objects.requireNonNull(request, "request");
        Objects.requireNonNull(callback, "callback");
        attempt(request, List.of(), null, callback);
    }

    private void attempt(Request request, List<String> tried, Response lastFailure, ResponseCallback callback) {
        // UC-01 step 2: only backends that accept traffic, admitted with probability f,
        // and on a retry only backends this request has not tried (6a).
        List<Backend> candidates = untried(candidates(), tried);
        // UC-01 step 3 and UC-02 step 7: the active strategy selects a candidate.
        Optional<Backend> chosen = strategy.select(request, candidates);
        if (chosen.isEmpty()) {
            complete(lastFailure != null ? lastFailure
                    : new Response(request, Outcome.REJECTED_NO_BACKEND, null, scheduler.now()), callback);
            return;
        }
        Backend backend = chosen.get();
        List<String> triedNow = append(tried, backend.id());
        boolean[] settled = new boolean[1];
        if (retryPolicy.attemptTimeout() != Double.POSITIVE_INFINITY) {
            scheduler.schedule(scheduler.now() + retryPolicy.attemptTimeout(), () -> {
                if (!settled[0]) {
                    settled[0] = true;
                    // UC-01 6a: the attempt timed out on this backend.
                    afterFailure(new Response(request, Outcome.TIMEOUT, backend.id(), scheduler.now()),
                            triedNow, callback);
                }
            });
        }
        // UC-01 step 4: dispatch via the chosen backend, which stays fixed for this attempt.
        backend.handle(request, response -> {
            if (settled[0]) {
                return; // late response of a timed-out attempt
            }
            settled[0] = true;
            if (response.outcome() == Outcome.SUCCESS) {
                complete(response, callback);
            } else {
                afterFailure(response, triedNow, callback);
            }
        });
    }

    private void afterFailure(Response failure, List<String> tried, ResponseCallback callback) {
        Request request = failure.request();
        if (request.attempt() >= retryPolicy.maxAttempts()) {
            complete(failure, callback); // UC-01 6b
            return;
        }
        attempt(request.nextAttempt(), tried, failure, callback); // UC-01 6a
    }

    private static List<Backend> untried(List<Backend> candidates, List<String> tried) {
        if (tried.isEmpty()) {
            return candidates;
        }
        List<Backend> left = new ArrayList<>(candidates.size());
        for (Backend backend : candidates) {
            if (!tried.contains(backend.id())) {
                left.add(backend);
            }
        }
        return left;
    }

    private static List<String> append(List<String> tried, String id) {
        List<String> next = new ArrayList<>(tried.size() + 1);
        next.addAll(tried);
        next.add(id);
        return next;
    }

    /** Returns the retry limit and attempt timeout of this load balancer. */
    public RetryPolicy retryPolicy() {
        return retryPolicy;
    }

    /**
     * Returns the backends that may receive the next request (SRS UC-01 step 2): in the
     * routing pool, accepting traffic, and admitted. Each call makes fresh admission draws.
     */
    List<Backend> candidates() {
        List<Backend> all = registry.all();
        List<Backend> admitted = null;
        for (int i = 0; i < all.size(); i++) {
            Backend backend = all.get(i);
            boolean keep = !removedFromPool.contains(backend.id()) && backend.acceptsTraffic()
                    && admitted(backend.admissionFactor());
            if (admitted == null && !keep) {
                // First excluded backend: copy the ones before it and continue filtering.
                admitted = new ArrayList<>(all.subList(0, i));
            } else if (admitted != null && keep) {
                admitted.add(backend);
            }
        }
        return admitted == null ? all : admitted;
    }

    private boolean admitted(double factor) {
        if (factor >= 1.0) {
            return true;
        }
        if (factor <= 0.0) {
            return false;
        }
        if (routingStream == null) {
            throw new IllegalStateException("admission factor " + factor
                    + " needs a routing stream; use the constructor that takes one");
        }
        return routingStream.nextDouble() < factor;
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
        // UC-01 step 7: publish the final outcome and complete the client callback.
        bus.publish(new RequestCompletedEvent(
                response.completionTime(), response.servedBy(), response.latency(), response.outcome()));
        callback.onComplete(response);
    }
}
