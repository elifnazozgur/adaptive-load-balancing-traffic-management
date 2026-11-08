package com.bil482.loadbalancer.balancer.strategy;

import com.bil482.loadbalancer.core.Request;
import com.bil482.loadbalancer.server.Backend;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Round Robin: gives the candidates requests in turn.
 *
 * <p><b>Design pattern: Strategy</b> (role: ConcreteStrategy); see
 * {@link LoadBalancingStrategy} for the pattern description.
 * <ul>
 *   <li><b>Metric:</b> over any number of requests to a fixed candidate list, the
 *       per-backend counts differ by at most 1 (AT-02, RR).</li>
 * </ul>
 *
 * <p>The strategy keeps one counter. Each call picks {@code candidates[counter mod n]}
 * and advances the counter, so a change in the candidate list is handled without extra
 * state. A new instance starts at the first candidate, which is how UC-02 alternative
 * flow 3a resets the strategy.
 */
public final class RoundRobinStrategy implements LoadBalancingStrategy {

    private long counter;

    @Override
    public Optional<Backend> select(Request request, List<Backend> candidates) {
        Objects.requireNonNull(request, "request");
        Objects.requireNonNull(candidates, "candidates");
        if (candidates.isEmpty()) {
            return Optional.empty();
        }
        int index = (int) Math.floorMod(counter, (long) candidates.size());
        counter++;
        return Optional.of(candidates.get(index));
    }

    @Override
    public String name() {
        return "ROUND_ROBIN";
    }
}
