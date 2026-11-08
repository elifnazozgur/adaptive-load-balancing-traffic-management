package com.bil482.loadbalancer.balancer.strategy;

import com.bil482.loadbalancer.core.Request;
import com.bil482.loadbalancer.server.Backend;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Smooth Weighted Round Robin: each backend gets a share of the requests proportional
 * to its weight, and its turns are spread out instead of coming in one block.
 *
 * <p><b>Design pattern: Strategy</b> (role: ConcreteStrategy); see
 * {@link LoadBalancingStrategy} for the pattern description.
 * <ul>
 *   <li><b>Metric:</b> over 10,000 requests to a fixed candidate list, each backend's
 *       share is within ±1 % of its weight share (AT-02, WRR). Adding this strategy
 *       changes at most 2 production files (NFR-M1).</li>
 * </ul>
 *
 * <p>Each backend has a current weight, kept by backend id. For every request the
 * current weight of each candidate grows by its configured weight, the candidate with
 * the highest current weight is chosen (the first one on a tie), and the chosen
 * candidate's current weight drops by the total weight of all candidates. With weights
 * 5, 1 and 1 this gives the order A A B A C A A instead of A A A A A B C.
 * A new instance starts with all current weights at zero, which is how UC-02
 * alternative flow 3a resets the strategy.
 */
public final class WeightedRoundRobinStrategy implements LoadBalancingStrategy {

    private final Map<String, Long> currentWeights = new HashMap<>();

    @Override
    public Optional<Backend> select(Request request, List<Backend> candidates) {
        Objects.requireNonNull(request, "request");
        Objects.requireNonNull(candidates, "candidates");
        if (candidates.isEmpty()) {
            return Optional.empty();
        }
        long totalWeight = 0;
        Backend best = null;
        long bestWeight = Long.MIN_VALUE;
        for (Backend candidate : candidates) {
            long current = currentWeights.getOrDefault(candidate.id(), 0L) + candidate.weight();
            currentWeights.put(candidate.id(), current);
            totalWeight += candidate.weight();
            if (current > bestWeight) {
                best = candidate;
                bestWeight = current;
            }
        }
        currentWeights.put(best.id(), bestWeight - totalWeight);
        return Optional.of(best);
    }

    @Override
    public String name() {
        return "WEIGHTED_ROUND_ROBIN";
    }
}
