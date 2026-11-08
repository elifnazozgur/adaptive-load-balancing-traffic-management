package com.bil482.loadbalancer.balancer.strategy;

import com.bil482.loadbalancer.core.Request;
import com.bil482.loadbalancer.server.Backend;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.random.RandomGenerator;

/**
 * Random: sends each request to a candidate chosen uniformly at random.
 *
 * <p><b>Design pattern: Strategy</b> (role: ConcreteStrategy); see
 * {@link LoadBalancingStrategy} for the pattern description.
 * <ul>
 *   <li><b>Metric:</b> over 10,000 requests the per-backend counts pass a χ² test for a
 *       uniform distribution with p &gt; 0.01 (AT-02, Random).</li>
 * </ul>
 *
 * <p>The random numbers come from the seeded routing stream that is passed in (later
 * through StrategyDependencies, #17), never from an unseeded generator, so the same
 * seed gives the same choices in every run (SRS PF-6).
 */
public final class RandomStrategy implements LoadBalancingStrategy {

    private final RandomGenerator routingStream;

    /**
     * @param routingStream the seeded random stream used for routing decisions
     * @throws NullPointerException if {@code routingStream} is {@code null}
     */
    public RandomStrategy(RandomGenerator routingStream) {
        this.routingStream = Objects.requireNonNull(routingStream, "routingStream");
    }

    @Override
    public Optional<Backend> select(Request request, List<Backend> candidates) {
        Objects.requireNonNull(request, "request");
        Objects.requireNonNull(candidates, "candidates");
        if (candidates.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(candidates.get(routingStream.nextInt(candidates.size())));
    }

    @Override
    public String name() {
        return "RANDOM";
    }
}
