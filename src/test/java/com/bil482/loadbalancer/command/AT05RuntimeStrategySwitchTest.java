package com.bil482.loadbalancer.command;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bil482.loadbalancer.balancer.LoadBalancer;
import com.bil482.loadbalancer.balancer.strategy.StrategyDependencies;
import com.bil482.loadbalancer.balancer.strategy.StrategyType;
import com.bil482.loadbalancer.core.Outcome;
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
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.SplittableRandom;
import org.junit.jupiter.api.Test;

/**
 * AT-05 Runtime strategy switch (Project Plan, SRS UC-02, PF-2).
 *
 * <p>Pass criteria: switch at t = 30 s; 0 requests after t routed by the old strategy;
 * 0 in-flight requests lost; a log entry for the switch; a repeated strategy is reset
 * and logged (UC-02 3a).
 *
 * <p>The run switches ROUND_ROBIN to WEIGHTED_ROUND_ROBIN at t = 30 s and selects
 * WEIGHTED_ROUND_ROBIN again at t = 60 s. Both strategies are deterministic, so the
 * backend of every request is checked against the order the active strategy must
 * produce, not against the strategy's name. {@code Uc02DemoTest} covers the demo's
 * switch to ADAPTIVE.
 */
class AT05RuntimeStrategySwitchTest {

    private static final long SEED = 42;
    private static final int TOTAL_REQUESTS = 900;   // about 90 s at 10 requests per second
    private static final double SWITCH_TIME = 30.0;
    private static final double REPEAT_TIME = 60.0;

    // Backend order of a fresh strategy for the registry S1, S2, S3 with weights 4, 2, 1.
    private static final List<String> ROUND_ROBIN_ORDER = List.of("S1", "S2", "S3");
    private static final List<String> WEIGHTED_ORDER = List.of("S1", "S2", "S1", "S3", "S1", "S2", "S1");

    @Test
    void everyRequestAfterTheSwitchIsRoutedByTheNewStrategy() {
        Run run = Run.execute();

        List<Response> beforeSwitch = run.arrivedBetween(0.0, SWITCH_TIME);
        List<Response> afterSwitch = run.arrivedBetween(SWITCH_TIME, REPEAT_TIME);
        List<Response> afterRepeat = run.arrivedBetween(REPEAT_TIME, Double.MAX_VALUE);
        assertFalse(beforeSwitch.isEmpty());
        assertFalse(afterSwitch.isEmpty());
        assertFalse(afterRepeat.isEmpty());

        // Before t the old strategy routes every request.
        assertEquals(0, countNotFollowing(ROUND_ROBIN_ORDER, beforeSwitch));
        // AT-05 criterion: 0 requests after t routed by the old strategy. The new strategy
        // routes every one of them, starting from its first choice.
        assertEquals(0, countNotFollowing(WEIGHTED_ORDER, afterSwitch));
        assertEquals(0, countNotFollowing(WEIGHTED_ORDER, afterRepeat));
    }

    @Test
    void noRequestInFlightAtTheSwitchIsLost() {
        Run run = Run.execute();

        // Requests that arrived before t but finished after it keep their backend.
        List<Response> inFlight = run.responses().stream()
                .filter(r -> r.request().arrivalTime() < SWITCH_TIME && r.completionTime() > SWITCH_TIME)
                .toList();
        assertFalse(inFlight.isEmpty(), "the run must have requests in flight at t");

        // AT-05 criterion: 0 in-flight requests lost; every request gets exactly one response.
        assertEquals(TOTAL_REQUESTS, run.responses().size());
        assertEquals(TOTAL_REQUESTS,
                new HashSet<>(run.responses().stream().map(r -> r.request().id()).toList()).size());
        assertTrue(run.responses().stream().allMatch(r -> r.outcome() == Outcome.SUCCESS));
        List<Response> beforeSwitch = run.arrivedBetween(0.0, SWITCH_TIME);
        for (Response response : inFlight) {
            int position = beforeSwitch.indexOf(response);
            assertEquals(ROUND_ROBIN_ORDER.get(position % ROUND_ROBIN_ORDER.size()), response.servedBy());
        }
    }

    @Test
    void theSwitchAndTheRepeatedSwitchAreLogged() {
        Run run = Run.execute();

        // AT-05 criterion: a log entry for the switch; UC-02 3a: the repeated one is logged too.
        assertEquals(List.of(
                new CommandLog.Entry(SWITCH_TIME, "switch strategy ROUND_ROBIN -> WEIGHTED_ROUND_ROBIN",
                        CommandLog.Result.APPLIED, null),
                new CommandLog.Entry(REPEAT_TIME, "switch strategy WEIGHTED_ROUND_ROBIN -> WEIGHTED_ROUND_ROBIN",
                        CommandLog.Result.APPLIED, null)),
                run.commands());
        assertEquals(List.of(
                new StrategyChangedEvent(SWITCH_TIME, "ROUND_ROBIN", "WEIGHTED_ROUND_ROBIN"),
                new StrategyChangedEvent(REPEAT_TIME, "WEIGHTED_ROUND_ROBIN", "WEIGHTED_ROUND_ROBIN")),
                run.changes());
    }

    @Test
    void theRepeatedStrategyStartsAgainInsteadOfContinuing() {
        Run run = Run.execute();
        int routedBeforeRepeat = run.arrivedBetween(SWITCH_TIME, REPEAT_TIME).size();
        List<Response> afterRepeat = run.arrivedBetween(REPEAT_TIME, Double.MAX_VALUE);

        // After a whole cycle the weighted order is back at its start, so a reset could not be
        // seen. The seeded run stops in the middle of a cycle; this guard keeps the test meaningful.
        assertNotEquals(0, routedBeforeRepeat % WEIGHTED_ORDER.size());

        // UC-02 3a: a fresh instance starts at S1; the old instance would have continued.
        List<String> actual = afterRepeat.stream().limit(WEIGHTED_ORDER.size())
                .map(Response::servedBy).toList();
        List<String> continued = new ArrayList<>();
        for (int i = 0; i < WEIGHTED_ORDER.size(); i++) {
            continued.add(WEIGHTED_ORDER.get((routedBeforeRepeat + i) % WEIGHTED_ORDER.size()));
        }
        assertEquals(WEIGHTED_ORDER, actual);
        assertNotEquals(continued, actual);
    }

    /** Counts the requests whose backend differs from the order of a freshly created strategy. */
    private static long countNotFollowing(List<String> order, List<Response> responses) {
        long count = 0;
        for (int i = 0; i < responses.size(); i++) {
            if (!order.get(i % order.size()).equals(responses.get(i).servedBy())) {
                count++;
            }
        }
        return count;
    }

    /** One seeded run with the switch at t = 30 s and the same strategy again at t = 60 s. */
    private record Run(List<Response> responses, List<CommandLog.Entry> commands,
                       List<StrategyChangedEvent> changes) {

        static Run execute() {
            EventScheduler scheduler = new EventScheduler(new SimulationClock());
            EventBus bus = new EventBus();
            CommandLog log = new CommandLog();
            ServerRegistry registry = new ServerRegistry(List.of(
                    new BackendServer(new ServerConfig("S1", 10, 4), scheduler),
                    new BackendServer(new ServerConfig("S2", 5, 2), scheduler),
                    new BackendServer(new ServerConfig("S3", 4, 1), scheduler)));
            SplittableRandom seeds = new SplittableRandom(SEED);
            SplittableRandom arrivals = seeds.split();
            SplittableRandom costs = seeds.split();
            StrategyDependencies dependencies = new StrategyDependencies(seeds.split(), bus);
            LoadBalancer balancer = new LoadBalancer(registry,
                    StrategyType.ROUND_ROBIN.create(dependencies), bus, scheduler);
            SimulationContext context = new SimulationContext(scheduler, log, balancer, dependencies);
            List<Response> responses = new ArrayList<>();
            List<StrategyChangedEvent> changes = new ArrayList<>();
            bus.subscribe(StrategyChangedEvent.class, changes::add);
            WorkloadGenerator workload = new WorkloadGenerator(scheduler, balancer, RateProfile.constant(10.0),
                    arrivals, costs, rng -> 1.0, responses::add);

            // UC-02 step 1: the switch and the repeated switch are commands on the timeline.
            context.schedule(new ScheduledCommand(SWITCH_TIME, new SwitchStrategyCommand("WEIGHTED_ROUND_ROBIN")));
            context.schedule(new ScheduledCommand(REPEAT_TIME, new SwitchStrategyCommand("WEIGHTED_ROUND_ROBIN")));
            workload.start(TOTAL_REQUESTS);
            while (responses.size() < TOTAL_REQUESTS) {
                scheduler.runUntil(scheduler.now() + 1.0);
            }
            return new Run(responses, log.entries(), changes);
        }

        /** Responses of the requests that arrived in [from, to), in arrival order. */
        List<Response> arrivedBetween(double from, double to) {
            return responses.stream()
                    .filter(r -> r.request().arrivalTime() >= from && r.request().arrivalTime() < to)
                    .sorted(Comparator.comparingDouble(r -> r.request().arrivalTime()))
                    .toList();
        }
    }
}
