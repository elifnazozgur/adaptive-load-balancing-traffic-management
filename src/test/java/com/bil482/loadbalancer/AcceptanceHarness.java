package com.bil482.loadbalancer;

import com.bil482.loadbalancer.balancer.LoadBalancer;
import com.bil482.loadbalancer.balancer.RetryPolicy;
import com.bil482.loadbalancer.balancer.strategy.StrategyDependencies;
import com.bil482.loadbalancer.balancer.strategy.StrategyType;
import com.bil482.loadbalancer.command.Command;
import com.bil482.loadbalancer.command.CommandLog;
import com.bil482.loadbalancer.command.DegradeServerCommand;
import com.bil482.loadbalancer.command.FailServerCommand;
import com.bil482.loadbalancer.command.RecoverServerCommand;
import com.bil482.loadbalancer.command.ScheduledCommand;
import com.bil482.loadbalancer.command.SimulationContext;
import com.bil482.loadbalancer.core.Request;
import com.bil482.loadbalancer.core.RequestHandler;
import com.bil482.loadbalancer.core.Response;
import com.bil482.loadbalancer.core.ResponseCallback;
import com.bil482.loadbalancer.engine.EventScheduler;
import com.bil482.loadbalancer.engine.SimulationClock;
import com.bil482.loadbalancer.engine.WorkloadGenerator;
import com.bil482.loadbalancer.experiment.ExperimentConfig;
import com.bil482.loadbalancer.experiment.MonitorType;
import com.bil482.loadbalancer.experiment.Scenario;
import com.bil482.loadbalancer.experiment.TimelineEvent;
import com.bil482.loadbalancer.health.EventBus;
import com.bil482.loadbalancer.health.HealthEvent;
import com.bil482.loadbalancer.health.HealthMonitor;
import com.bil482.loadbalancer.health.HeartbeatHealthMonitor;
import com.bil482.loadbalancer.health.PollingHealthMonitor;
import com.bil482.loadbalancer.resilience.CircuitBreakerConfig;
import com.bil482.loadbalancer.resilience.CircuitBreakerProxy;
import com.bil482.loadbalancer.resilience.FaultToleranceManager;
import com.bil482.loadbalancer.server.Backend;
import com.bil482.loadbalancer.server.BackendServer;
import com.bil482.loadbalancer.server.ServerConfig;
import com.bil482.loadbalancer.server.ServerRegistry;
import com.bil482.loadbalancer.server.state.HealthStatus;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.SplittableRandom;

/**
 * One fixed-duration run wired as in ScenarioRunner (proxies, retry, monitor, fault
 * timeline), with observation points the runner does not expose: every HealthEvent, every
 * dispatch the load balancer makes and every final response.
 *
 * <p>Design decisions:
 * <ul>
 *   <li>ScenarioRunner is not changed for tests; its object graph is private, so the same
 *       wiring is repeated here with the same seed split (PF-6).</li>
 *   <li>A recording decorator is the outermost layer of each registry entry, so it sees
 *       exactly what the load balancer sends, including attempts the circuit rejects.</li>
 *   <li>The bus is synchronous, so the pool view is exact: a dispatch is out of pool if it
 *       happens after the backend's DOWN event and before the event that leaves DOWN.</li>
 * </ul>
 */
final class AcceptanceHarness {

    /** Simulation seconds after the arrival window, enough for every retry and timeout. */
    static final double DRAIN_SECONDS = 30.0;

    /** One call of {@code handle} on a backend; {@code inPool} is false after its DOWN event. */
    record Dispatch(String backend, String request, double time, boolean inPool) { }

    final EventScheduler scheduler = new EventScheduler(new SimulationClock());
    final EventBus bus = new EventBus();
    final List<BackendServer> servers = new ArrayList<>();
    final List<HealthEvent> healthEvents = new ArrayList<>();
    final List<Dispatch> dispatches = new ArrayList<>();
    final List<Response> responses = new ArrayList<>();
    final LoadBalancer balancer;

    private final Set<String> outOfPool = new HashSet<>();
    private final Scenario scenario;
    private final HealthMonitor monitor;
    private final WorkloadGenerator workload;
    private long accepted;

    AcceptanceHarness(Scenario scenario, StrategyType strategy, MonitorType monitorType, long seed) {
        if (!scenario.hasFixedDuration()) {
            throw new IllegalArgumentException("the harness runs fixed-duration scenarios only");
        }
        this.scenario = scenario;
        SplittableRandom seeds = new SplittableRandom(seed);
        SplittableRandom arrivals = seeds.split();
        SplittableRandom costs = seeds.split();
        SplittableRandom routing = seeds.split();

        // Subscribed before the load balancer, so the pool view changes first.
        bus.subscribe(HealthEvent.class, this::onHealthEvent);
        List<CircuitBreakerProxy> proxies = new ArrayList<>();
        List<Backend> routed = new ArrayList<>();
        for (ServerConfig config : scenario.backends()) {
            BackendServer server = new BackendServer(config, scheduler);
            CircuitBreakerProxy proxy = new CircuitBreakerProxy(server, CircuitBreakerConfig.DEFAULT, scheduler);
            servers.add(server);
            proxies.add(proxy);
            routed.add(new Recording(proxy));
        }
        StrategyDependencies dependencies = new StrategyDependencies(routing, bus);
        balancer = new LoadBalancer(new ServerRegistry(routed), strategy.create(dependencies), bus,
                scheduler, routing, RetryPolicy.DEFAULT);
        monitor = switch (monitorType) {
            case POLLING -> new PollingHealthMonitor(servers, bus, scheduler);
            case HEARTBEAT -> new HeartbeatHealthMonitor(servers, bus, scheduler);
        };
        bus.subscribe(HealthEvent.class, new FaultToleranceManager(proxies));

        SimulationContext context = new SimulationContext(scheduler, new CommandLog(), balancer,
                dependencies, servers);
        for (TimelineEvent event : scenario.timeline()) {
            context.schedule(new ScheduledCommand(event.time(), command(event)));
        }
        double end = scenario.duration().getAsDouble();
        RequestHandler client = (request, callback) -> {
            if (scheduler.now() >= end) {
                return; // same rule as ScenarioRunner: no new request after the window
            }
            accepted++;
            balancer.handle(request, callback);
        };
        workload = new WorkloadGenerator(scheduler, client, scenario.arrivals(), arrivals, costs,
                scenario.cost(), responses::add);
    }

    /** Runs the arrival window and the drain period; may be called once. */
    AcceptanceHarness run() {
        double end = scenario.duration().getAsDouble();
        monitor.start();
        workload.start(ExperimentConfig.MAX_REQUESTS);
        scheduler.runUntil(end + DRAIN_SECONDS);
        monitor.stop();
        return this;
    }

    long accepted() {
        return accepted;
    }

    BackendServer server(String id) {
        return servers.stream().filter(s -> s.id().equals(id)).findFirst().orElseThrow();
    }

    private void onHealthEvent(HealthEvent event) {
        healthEvents.add(event);
        if (event.to() == HealthStatus.DOWN) {
            outOfPool.add(event.backend());
        } else if (event.from() == HealthStatus.DOWN) {
            outOfPool.remove(event.backend());
        }
    }

    private static Command command(TimelineEvent event) {
        return switch (event.action()) {
            case FAIL -> new FailServerCommand(event.backendId());
            case RECOVER -> new RecoverServerCommand(event.backendId());
            case DEGRADE -> new DegradeServerCommand(event.backendId(), event.slowdownFactor());
        };
    }

    /** Records each dispatch, then forwards every call unchanged. */
    private final class Recording implements Backend {
        private final Backend target;

        Recording(Backend target) {
            this.target = target;
        }

        @Override
        public void handle(Request request, ResponseCallback callback) {
            dispatches.add(new Dispatch(target.id(), request.id(), scheduler.now(),
                    !outOfPool.contains(target.id())));
            target.handle(request, callback);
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

        @Override
        public HealthStatus status() {
            return target.status();
        }

        @Override
        public boolean acceptsTraffic() {
            return target.acceptsTraffic();
        }

        @Override
        public double admissionFactor() {
            return target.admissionFactor();
        }
    }
}