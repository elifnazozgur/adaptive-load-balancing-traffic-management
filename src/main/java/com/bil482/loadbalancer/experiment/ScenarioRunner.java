package com.bil482.loadbalancer.experiment;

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
import com.bil482.loadbalancer.core.RequestHandler;
import com.bil482.loadbalancer.engine.EventScheduler;
import com.bil482.loadbalancer.engine.SimulationClock;
import com.bil482.loadbalancer.engine.WorkloadGenerator;
import com.bil482.loadbalancer.health.EventBus;
import com.bil482.loadbalancer.health.HealthEvent;
import com.bil482.loadbalancer.health.HealthMonitor;
import com.bil482.loadbalancer.health.HeartbeatHealthMonitor;
import com.bil482.loadbalancer.health.PollingHealthMonitor;
import com.bil482.loadbalancer.metrics.MetricsCollector;
import com.bil482.loadbalancer.metrics.RunReport;
import com.bil482.loadbalancer.resilience.CircuitBreakerProxy;
import com.bil482.loadbalancer.resilience.FaultToleranceManager;
import com.bil482.loadbalancer.server.Backend;
import com.bil482.loadbalancer.server.BackendServer;
import com.bil482.loadbalancer.server.ServerConfig;
import com.bil482.loadbalancer.server.ServerRegistry;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.SplittableRandom;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Runs every scenario × strategy × monitor × seed of an experiment, each in a fresh
 * simulation, and collects one {@link RunResult} per run (SRS UC-04 steps 3–5, 4a, PF-5,
 * PF-6, NFR-R3, UI-5; Architecture C1).
 *
 * <p>This class is the composition root of a run (Architecture §10): it is the only place
 * that knows the concrete classes and wires them together.
 *
 * <p><b>Design pattern: Command</b> (role: Client). The scenario timeline is turned into
 * fail-server, recover-server and degrade-server commands that the
 * {@link SimulationContext} (Invoker) runs at their simulation time (UC-05).
 *
 * <p>Design decisions:
 * <ul>
 *   <li>One {@link SplittableRandom} is created from the run seed and split, in this order,
 *       into the arrival, cost and routing streams, as in the PA2 UC-02 run. A fourth
 *       stream supplies an independent monitor start phase, without changing those
 *       existing streams or the offered workload (PF-6).</li>
 *   <li>The actual failure and restart times are given to the metrics collector in the
 *       same simulation event as the command: the failure just before the crash, the
 *       restart just after it (#86).</li>
 *   <li>A scenario with a fixed duration accepts arrivals until that time and drops later
 *       ones. A run ends when every accepted request has its final response; the elapsed
 *       simulation time at that moment is the run duration used for throughput.</li>
 *   <li>Any exception inside a run marks that run failed with its message; the next run
 *       starts with a fresh simulation (4a).</li>
 * </ul>
 */
public final class ScenarioRunner {

    /** Simulation seconds a run may continue after its last arrival before it is aborted. */
    static final double DRAIN_LIMIT = 3600.0;

    private final Consumer<String> progress;
    private final Function<RunSpec, RunReport> execute;

    /**
     * @param progress receives one progress line per run, for example
     *                 {@code "run 1/25  HETEROGENEOUS  ROUND_ROBIN  seed 42"} (UI-5)
     */
    public ScenarioRunner(Consumer<String> progress) {
        this(progress, spec -> new Run(spec).execute());
    }

    /** Test seam: runs each spec with {@code execute} instead of a real simulation. */
    ScenarioRunner(Consumer<String> progress, Function<RunSpec, RunReport> execute) {
        this.progress = Objects.requireNonNull(progress, "progress");
        this.execute = Objects.requireNonNull(execute, "execute");
    }

    /**
     * Runs the whole experiment in the order scenario, strategy, monitor, seed; seeds vary
     * fastest. Circuit breaker and retry are on.
     *
     * @return one result per run, in run order
     */
    public List<RunResult> run(ExperimentConfig config) {
        Objects.requireNonNull(config, "config");
        List<RunSpec> specs = new ArrayList<>(config.runCount());
        for (ScenarioType scenario : config.scenarios()) {
            for (StrategyType strategy : config.strategies()) {
                for (MonitorType monitor : config.monitors()) {
                    for (long seed : config.seeds()) {
                        specs.add(RunSpec.of(scenario, strategy, monitor, seed, config.requests(),
                                config.parameters()));
                    }
                }
            }
        }
        return run(specs, config.monitors().size() > 1);
    }

    /**
     * Runs the given runs in order (also used by the experiments of SRS §5.5.3).
     *
     * @param showMonitor whether the progress line names the monitor
     * @return one result per run, in run order
     */
    public List<RunResult> run(List<RunSpec> specs, boolean showMonitor) {
        List<RunResult> results = new ArrayList<>(specs.size());
        for (int i = 0; i < specs.size(); i++) {
            RunSpec spec = specs.get(i);
            progress.accept(String.format(Locale.ROOT, "run %d/%d  %s  %s%s  seed %d", i + 1, specs.size(),
                    spec.scenario().name(), spec.strategy().name(),
                    showMonitor ? "  " + spec.monitor().name() : "", spec.seed()));
            results.add(runOne(spec));
        }
        return List.copyOf(results);
    }

    /**
     * Runs one combination in a fresh simulation.
     *
     * @return the report, or the failure message if the run threw an exception (UC-04 4a)
     */
    public RunResult runOne(RunSpec spec) {
        Objects.requireNonNull(spec, "spec");
        try {
            return RunResult.completed(spec, execute.apply(spec));
        } catch (RuntimeException e) {
            String message = e.getMessage() == null ? e.getClass().getSimpleName()
                    : e.getClass().getSimpleName() + ": " + e.getMessage();
            return RunResult.failed(spec, message);
        }
    }

    /** The object graph of one run; discarded afterwards (Architecture §8, lifecycle). */
    private static final class Run {
        private final RunSpec spec;
        private final Scenario scenario;
        private final EventScheduler scheduler = new EventScheduler(new SimulationClock());
        private final EventBus bus = new EventBus();
        private long accepted;
        private long completed;
        private double lastCompletion;

        Run(RunSpec spec) {
            this.spec = spec;
            this.scenario = spec.scenario().scenario();
        }

        RunReport execute() {
            SimulationParameters p = spec.parameters();
            SplittableRandom seeds = new SplittableRandom(spec.seed());
            SplittableRandom arrivals = seeds.split();
            SplittableRandom costs = seeds.split();
            SplittableRandom routing = seeds.split();
            SplittableRandom monitoring = seeds.split();

            List<BackendServer> servers = new ArrayList<>();
            for (ServerConfig config : scenario.backends()) {
                servers.add(new BackendServer(config, scheduler));
            }
            // UC-01 P2: every backend is wrapped by its circuit-breaker proxy (ADR-04).
            List<CircuitBreakerProxy> proxies = new ArrayList<>();
            List<Backend> routed = new ArrayList<>();
            for (BackendServer server : servers) {
                if (spec.circuitBreaker()) {
                    CircuitBreakerProxy proxy = new CircuitBreakerProxy(server, p.circuitBreaker(), scheduler);
                    proxies.add(proxy);
                    routed.add(proxy);
                } else {
                    routed.add(server);
                }
            }
            StrategyDependencies dependencies = new StrategyDependencies(routing, bus);
            RetryPolicy policy = new RetryPolicy(spec.retry() ? p.maxRetries() : 0, p.requestTimeout());
            LoadBalancer balancer = new LoadBalancer(new ServerRegistry(routed),
                    spec.strategy().create(dependencies), bus, scheduler, routing, policy);

            HealthMonitor monitor = monitor(servers, p);
            bus.subscribe(HealthEvent.class, new FaultToleranceManager(proxies));
            MetricsCollector metrics = new MetricsCollector(bus, servers, monitor);
            SimulationContext context = new SimulationContext(scheduler, new CommandLog(), balancer,
                    dependencies, servers);
            scheduleTimeline(context, metrics);

            boolean fixed = scenario.hasFixedDuration();
            double end = fixed ? scenario.duration().getAsDouble() : Double.POSITIVE_INFINITY;
            RequestHandler client = (request, callback) -> {
                if (scheduler.now() >= end) {
                    return; // after the fixed duration no new request enters the system
                }
                accepted++;
                balancer.handle(request, callback);
            };
            WorkloadGenerator workload = new WorkloadGenerator(scheduler, client, scenario.arrivals(),
                    arrivals, costs, scenario.cost(), response -> {
                        completed++;
                        lastCompletion = Math.max(lastCompletion, response.completionTime());
                    });
            long requests = fixed ? ExperimentConfig.MAX_REQUESTS : spec.requests();
            // UC-04 measurement setup: avoid aligning every probe with the fixed fault
            // timeline. The same seed gives a paired phase fraction across detectors;
            // workload and routing retain their original independent streams.
            double monitorInterval = spec.monitor() == MonitorType.POLLING
                    ? p.probeInterval() : p.heartbeatInterval();
            double monitorPhase = monitoring.nextDouble(monitorInterval);
            scheduler.schedule(monitorPhase, monitor::start);
            workload.start(requests);
            drive(fixed, end, requests);
            monitor.stop();
            try (metrics) {
                // UC-04 step 5: a fixed scenario includes the whole arrival window,
                // even when its final response happens just before that window ends.
                double duration = fixed ? Math.max(end, lastCompletion) : lastCompletion;
                return metrics.report(scenario.name(), spec.strategy().name(), spec.monitor().name(),
                        spec.seed(), duration);
            }
        }

        private void drive(boolean fixed, double end, long requests) {
            double lastArrival = 0.0;
            while (true) {
                boolean arrivalsDone = fixed ? scheduler.now() >= end : accepted == requests;
                if (arrivalsDone && completed == accepted) {
                    return;
                }
                if (!arrivalsDone) {
                    lastArrival = scheduler.now();
                } else if (scheduler.now() - lastArrival > DRAIN_LIMIT) {
                    throw new IllegalStateException(accepted - completed
                            + " requests did not complete within " + DRAIN_LIMIT + " s after the last arrival");
                }
                double step = fixed && scheduler.now() < end ? Math.min(1.0, end - scheduler.now()) : 1.0;
                scheduler.runUntil(scheduler.now() + step);
            }
        }

        private HealthMonitor monitor(List<BackendServer> servers, SimulationParameters p) {
            return switch (spec.monitor()) {
                case POLLING -> new PollingHealthMonitor(servers, bus, scheduler, p.probeInterval());
                case HEARTBEAT -> new HeartbeatHealthMonitor(servers, bus, scheduler,
                        p.heartbeatInterval(), p.heartbeatTimeout());
            };
        }

        // UC-04 step 3: the scenario timeline becomes UC-05 commands.
        private void scheduleTimeline(SimulationContext context, MetricsCollector metrics) {
            for (TimelineEvent event : scenario.timeline()) {
                double t = event.time();
                String id = event.backendId();
                Command command = switch (event.action()) {
                    case FAIL -> new FailServerCommand(id);
                    case RECOVER -> new RecoverServerCommand(id);
                    case DEGRADE -> new DegradeServerCommand(id, event.slowdownFactor());
                };
                // Same-time actions run in scheduling order (EventScheduler), so the failure
                // is recorded just before the crash and the restart just after it.
                if (event.action() == TimelineEvent.Action.FAIL) {
                    scheduler.schedule(t, () -> metrics.recordFailure(id, scheduler.now()));
                }
                context.schedule(new ScheduledCommand(t, command));
                if (event.action() == TimelineEvent.Action.RECOVER) {
                    scheduler.schedule(t, () -> metrics.recordRestart(id, scheduler.now()));
                }
            }
        }
    }
}
