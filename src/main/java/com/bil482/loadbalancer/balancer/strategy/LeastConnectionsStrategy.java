package com.bil482.loadbalancer.balancer.strategy;

import com.bil482.loadbalancer.core.Request;
import com.bil482.loadbalancer.server.Backend;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Least Connections: sends the request to the backend with the fewest active
 * connections, so a slow or busy backend receives fewer new requests.
 *
 * <p><b>Design pattern: Strategy</b> (role: ConcreteStrategy); see
 * {@link LoadBalancingStrategy} for the pattern description.
 * <ul>
 *   <li><b>Metric:</b> the chosen backend always has the fewest active connections
 *       among the candidates (AT-02, LC).</li>
 * </ul>
 *
 * <p>On a tie the candidate that comes first in the list wins, so the result is
 * deterministic and runs can be reproduced (SRS PF-6). The strategy keeps no state:
 * the connection counts come from the backends themselves.
 */
public final class LeastConnectionsStrategy implements LoadBalancingStrategy {

    @Override
    public Optional<Backend> select(Request request, List<Backend> candidates) {
        Objects.requireNonNull(request, "request");
        Objects.requireNonNull(candidates, "candidates");
        Backend best = null;
        for (Backend candidate : candidates) {
            if (best == null || candidate.activeConnections() < best.activeConnections()) {
                best = candidate;
            }
        }
        return Optional.ofNullable(best);
    }

    @Override
    public String name() {
        return "LEAST_CONNECTIONS";
    }
}
