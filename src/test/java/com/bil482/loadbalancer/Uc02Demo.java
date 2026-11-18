package com.bil482.loadbalancer;

import com.bil482.loadbalancer.balancer.LoadBalancer;
import com.bil482.loadbalancer.balancer.strategy.StrategyDependencies;
import com.bil482.loadbalancer.balancer.strategy.StrategyType;
import com.bil482.loadbalancer.command.CommandLog;
import com.bil482.loadbalancer.command.ScheduledCommand;
import com.bil482.loadbalancer.command.SimulationContext;
import com.bil482.loadbalancer.command.SwitchStrategyCommand;
import com.bil482.loadbalancer.core.Request;
import com.bil482.loadbalancer.core.RequestHandler;
import com.bil482.loadbalancer.core.Response;
import com.bil482.loadbalancer.engine.EventScheduler;
import com.bil482.loadbalancer.engine.RateProfile;
import com.bil482.loadbalancer.engine.SimulationClock;
import com.bil482.loadbalancer.engine.WorkloadGenerator;
import com.bil482.loadbalancer.health.EventBus;
import com.bil482.loadbalancer.health.StrategyChangedEvent;
import com.bil482.loadbalancer.server.BackendServer;
import com.bil482.loadbalancer.server.ServerConfig;
import com.bil482.loadbalancer.server.ServerRegistry;
import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;

/**
 * The PA2 UC-02 demonstration run (SDD §6.2, §10), kept as test evidence for AT-05 after
 * the command-line interface replaced the demo main (#88, SDD §17.1).
 * Each call builds a fresh run; no strategy, subscription or random stream is shared.
 */
final class Uc02Demo {
    static final long SEED = 42;
    static final int TOTAL_REQUESTS = 1_000;
    static final double SWITCH_TIME = 30.0;

    private Uc02Demo() { }

    static Result run() {
        EventScheduler scheduler = new EventScheduler(new SimulationClock());
        EventBus bus = new EventBus();
        CommandLog log = new CommandLog();
        ServerRegistry registry = new ServerRegistry(List.of(
                new BackendServer(new ServerConfig("S1", 200, 4), scheduler),
                new BackendServer(new ServerConfig("S2", 100, 2), scheduler),
                new BackendServer(new ServerConfig("S3", 50, 1), scheduler)));

        // Separate seeded streams keep the offered workload independent of routing.
        SplittableRandom seeds = new SplittableRandom(SEED);
        SplittableRandom arrivals = seeds.split();
        SplittableRandom costs = seeds.split();
        StrategyDependencies dependencies = new StrategyDependencies(seeds.split(), bus);
        LoadBalancer balancer = new LoadBalancer(registry,
                StrategyType.ROUND_ROBIN.create(dependencies), bus, scheduler);
        SimulationContext context = new SimulationContext(scheduler, log, balancer, dependencies);
        List<Response> responses = new ArrayList<>();
        List<Dispatch> dispatches = new ArrayList<>();
        List<StrategyChangedEvent> changes = new ArrayList<>();
        bus.subscribe(StrategyChangedEvent.class, changes::add);
        RequestHandler client = (request, callback) -> {
            dispatches.add(new Dispatch(request, balancer.strategy().name()));
            balancer.handle(request, callback);
        };
        WorkloadGenerator workload = new WorkloadGenerator(scheduler, client, RateProfile.constant(20.0),
                arrivals, costs, rng -> 1.0, responses::add);

        // UC-02 step 1: the operator's switch is executed by the simulation timeline.
        context.schedule(new ScheduledCommand(SWITCH_TIME, new SwitchStrategyCommand("ADAPTIVE")));
        workload.start(TOTAL_REQUESTS);
        scheduler.runUntil(SWITCH_TIME);
        // Drain every final response, including requests still in flight at the switch.
        // Advance virtual time only; there are no threads or wall-clock waits.
        while (responses.size() < TOTAL_REQUESTS) {
            scheduler.runUntil(scheduler.now() + 1.0);
        }
        double finishedAt = responses.stream().mapToDouble(Response::completionTime).max().orElse(0.0);
        return new Result(responses, dispatches, log.entries(), changes, finishedAt, balancer.strategy().name());
    }

    record Dispatch(Request request, String strategy) { }

    /** Immutable observations, independent of the mutable components of the completed run. */
    record Result(List<Response> responses, List<Dispatch> dispatches, List<CommandLog.Entry> commands,
                  List<StrategyChangedEvent> changes, double finishedAt, String finalStrategy) {
        Result {
            responses = List.copyOf(responses);
            dispatches = List.copyOf(dispatches);
            commands = List.copyOf(commands);
            changes = List.copyOf(changes);
        }
    }
}
