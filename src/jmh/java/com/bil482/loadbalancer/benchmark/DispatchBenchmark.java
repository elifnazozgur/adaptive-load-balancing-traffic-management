package com.bil482.loadbalancer.benchmark;

import com.bil482.loadbalancer.balancer.strategy.LoadBalancingStrategy;
import com.bil482.loadbalancer.balancer.strategy.StrategyDependencies;
import com.bil482.loadbalancer.balancer.strategy.StrategyType;
import com.bil482.loadbalancer.core.Outcome;
import com.bil482.loadbalancer.core.Request;
import com.bil482.loadbalancer.core.ResponseCallback;
import com.bil482.loadbalancer.health.EventBus;
import com.bil482.loadbalancer.health.RequestCompletedEvent;
import com.bil482.loadbalancer.server.Backend;
import com.bil482.loadbalancer.server.state.HealthStatus;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.SplittableRandom;
import java.util.concurrent.TimeUnit;
import org.openjdk.jmh.annotations.*;

/**
 * AT-16 / NFR-P2: measure the Strategy interface's select() boundary with 50 candidates.
 * Setup and candidate filtering are outside the measurement. JMH consumes the returned
 * Optional; no routing result is discarded. Each thread owns its Factory Method product,
 * seeded random stream and Observer bus, so strategies share no mutable benchmark state.
 */
@State(Scope.Thread)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@Warmup(iterations = 3, time = 1)
@Measurement(iterations = 5, time = 1)
@Fork(2)
public class DispatchBenchmark {
    @Param({"ROUND_ROBIN", "WEIGHTED_ROUND_ROBIN", "LEAST_CONNECTIONS", "RANDOM", "ADAPTIVE"})
    public String strategy;

    private LoadBalancingStrategy algorithm;
    private List<Backend> candidates;
    private Request request;

    @Setup(Level.Trial)
    public void setup() {
        EventBus bus = new EventBus();
        algorithm = StrategyType.fromName(strategy).create(new StrategyDependencies(new SplittableRandom(42), bus));
        List<Backend> servers = new ArrayList<>();
        for (int i = 0; i < 50; i++) {
            servers.add(new Candidate("S" + i, 1 + i % 4, i % 7));
            bus.publish(new RequestCompletedEvent(1, "S" + i, 0.005 + i * 0.0001, Outcome.SUCCESS));
        }
        candidates = List.copyOf(servers);
        request = new Request("benchmark", 0, 1, 1);
    }

    @Benchmark
    public Optional<Backend> select() {
        return algorithm.select(request, candidates);
    }

    /** Read-only Proxy Subject fixture: forwarding must never occur in select(). */
    private record Candidate(String id, int weight, int activeConnections) implements Backend {
        @Override public int capacity() { return 100; }
        @Override public HealthStatus status() { return HealthStatus.HEALTHY; }
        @Override public boolean acceptsTraffic() { return true; }
        @Override public double admissionFactor() { return 1; }
        @Override public void handle(Request r, ResponseCallback callback) {
            throw new AssertionError("select must not forward a request");
        }
    }
}
