package com.bil482.loadbalancer.command;

import com.bil482.loadbalancer.balancer.LoadBalancer;
import com.bil482.loadbalancer.balancer.strategy.StrategyType;
import java.util.Objects;

/**
 * Switches the load-balancing strategy of the running simulation (SRS UC-02, PF-2).
 *
 * <p><b>Design pattern: Command</b> (role: ConcreteCommand; the {@link LoadBalancer} is the
 * Receiver); see {@link Command} for the pattern description.
 * <ul>
 *   <li><b>Metric:</b> every switch produces 1 CommandLog entry, and 100 % of requests that
 *       arrive after the switch time use the new strategy (AT-05).</li>
 * </ul>
 *
 * <p>The strategy is named as text, as an operator would type it, for example
 * {@code "adaptive"}. An unknown name makes {@link StrategyType#fromName} throw
 * {@link IllegalArgumentException}; the active strategy stays unchanged and
 * {@link SimulationContext} logs the command as rejected (UC-02 2a). Naming the active
 * strategy again is a valid switch: a fresh instance replaces it and its state is reset
 * (UC-02 3a).
 */
public final class SwitchStrategyCommand implements Command {

    private final String strategyName;
    private String previousStrategy;
    private String newStrategy;

    /**
     * @param strategyName the name of the strategy to switch to; case is ignored
     * @throws NullPointerException if {@code strategyName} is {@code null}
     */
    public SwitchStrategyCommand(String strategyName) {
        this.strategyName = Objects.requireNonNull(strategyName, "strategyName");
    }

    @Override
    public void execute(SimulationContext context) {
        // UC-02 step 2: the name is resolved; an unknown name throws before anything changes.
        StrategyType type = StrategyType.fromName(strategyName);
        LoadBalancer loadBalancer = context.loadBalancer();
        String previous = loadBalancer.strategy().name();
        // UC-02 step 3: a fresh strategy is built with the run's collaborators.
        loadBalancer.setStrategy(type.create(context.strategyDependencies()));
        previousStrategy = previous;
        newStrategy = type.name();
    }

    /**
     * @return {@code "switch strategy OLD -> NEW"} after a successful switch, otherwise
     *         {@code "switch strategy to 'name'"} with the name as it was given
     */
    @Override
    public String description() {
        if (newStrategy == null) {
            return "switch strategy to '" + strategyName + "'";
        }
        return "switch strategy " + previousStrategy + " -> " + newStrategy;
    }
}
