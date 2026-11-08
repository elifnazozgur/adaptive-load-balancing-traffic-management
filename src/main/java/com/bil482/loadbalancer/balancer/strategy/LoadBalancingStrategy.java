package com.bil482.loadbalancer.balancer.strategy;

import com.bil482.loadbalancer.core.Request;
import com.bil482.loadbalancer.server.Backend;
import java.util.List;
import java.util.Optional;

/**
 * A load-balancing algorithm: chooses one backend for a request.
 *
 * <p><b>Design pattern: Strategy</b> (role: Strategy).
 * <ul>
 *   <li><b>Intent:</b> define a family of routing algorithms, encapsulate each one, and
 *       make them interchangeable.</li>
 *   <li><b>Motivation:</b> the project compares algorithms under different workloads, and
 *       UC-02 replaces the active algorithm while the simulation runs (SRS PF-1, PF-2).
 *       The load balancer must not know which algorithm it uses.</li>
 *   <li><b>Improvement:</b> each algorithm is one class with its own state and its own
 *       test; a new algorithm needs no change in the load balancer (Open/Closed).</li>
 *   <li><b>Metric:</b> a new strategy changes at most 2 production files (NFR-M1, AT-18).</li>
 * </ul>
 *
 * <p>The load balancer (the Context) builds the candidate list and calls {@link #select}
 * for every request. Strategies keep their own state, for example a round-robin index,
 * and do not deal with server health.
 */
public interface LoadBalancingStrategy {

    /**
     * Chooses the backend for {@code request}.
     *
     * @param request    the request to route
     * @param candidates the backends that may receive the request, in a stable order;
     *                   the list is not modified
     * @return one element of {@code candidates}, or an empty Optional if the list is empty
     */
    Optional<Backend> select(Request request, List<Backend> candidates);

    /**
     * @return the strategy name, equal to the matching {@code StrategyType} constant name,
     *         for example {@code "ROUND_ROBIN"}
     */
    String name();
}
