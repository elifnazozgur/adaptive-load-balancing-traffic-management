package com.bil482.loadbalancer.balancer.strategy;

import java.util.Arrays;
import java.util.Locale;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * The five load-balancing strategies and how each one is created.
 *
 * <p><b>Design pattern: Factory Method</b> (role: Creator; each constant is a
 * ConcreteCreator and {@link LoadBalancingStrategy} is the Product).
 * <ul>
 *   <li><b>Intent:</b> define an interface for creating an object, but let subclasses
 *       decide which class to instantiate.</li>
 *   <li><b>Motivation:</b> in UC-02 the operator names the new strategy as text (step 2).
 *       The name must be checked in one place, an unknown name must be rejected with the
 *       valid names (2a, NFR-U1), and some strategies need collaborators: the seeded
 *       routing stream and the event bus (step 3).</li>
 *   <li><b>Improvement:</b> all creation knowledge is in this file; callers depend only on
 *       the product interface, so a wrongly wired strategy (for example an unseeded random
 *       generator, SRS PF-6) cannot be built anywhere else.</li>
 *   <li><b>Metric:</b> a new strategy needs 1 new constant here; 100 % of unknown names are
 *       rejected with the 5 valid names (AT-06).</li>
 * </ul>
 *
 * <p>Every call to {@link #create} returns a new instance, so selecting the active
 * strategy again resets its state (UC-02 3a).
 */
public enum StrategyType {

    DUMMY {
        @Override
        public LoadBalancingStrategy create(StrategyDependencies dependencies) {
            Objects.requireNonNull(dependencies, "dependencies");
            return new DummyStrategy();
        }
    },

    ROUND_ROBIN {
        @Override
        public LoadBalancingStrategy create(StrategyDependencies dependencies) {
            Objects.requireNonNull(dependencies, "dependencies");
            return new RoundRobinStrategy();
        }
    },
    WEIGHTED_ROUND_ROBIN {
        @Override
        public LoadBalancingStrategy create(StrategyDependencies dependencies) {
            Objects.requireNonNull(dependencies, "dependencies");
            return new WeightedRoundRobinStrategy();
        }
    },
    LEAST_CONNECTIONS {
        @Override
        public LoadBalancingStrategy create(StrategyDependencies dependencies) {
            Objects.requireNonNull(dependencies, "dependencies");
            return new LeastConnectionsStrategy();
        }
    },
    RANDOM {
        @Override
        public LoadBalancingStrategy create(StrategyDependencies dependencies) {
            return new RandomStrategy(dependencies.routingStream());
        }
    },
    ADAPTIVE {
        @Override
        public LoadBalancingStrategy create(StrategyDependencies dependencies) {
            // UC-02 step 3: the new adaptive strategy subscribes to completion events.
            return AdaptiveStrategy.subscribedTo(dependencies.bus());
        }
    };

    /**
     * Creates a new strategy of this type (the factory method).
     *
     * @param dependencies the collaborators the strategy may need
     * @return a new strategy whose {@code name()} equals {@link #name()}
     * @throws NullPointerException if {@code dependencies} is {@code null}
     */
    public abstract LoadBalancingStrategy create(StrategyDependencies dependencies);

    /**
     * Resolves a strategy name, ignoring case (UC-02 step 2).
     *
     * @param name the name given by the operator, for example {@code "least_connections"}
     * @return the matching type
     * @throws IllegalArgumentException if the name is unknown; the message names the value
     *                                  and lists the 5 valid names (UC-02 2a, NFR-U1)
     * @throws NullPointerException     if {@code name} is {@code null}
     */
    public static StrategyType fromName(String name) {
        Objects.requireNonNull(name, "name");
        String key = name.trim().toUpperCase(Locale.ROOT);
        for (StrategyType type : values()) {
            if (type.name().equals(key)) {
                return type;
            }
        }
        throw new IllegalArgumentException("Unknown strategy '" + name + "'. Valid values: " + validNames());
    }

    /** Returns the valid names, separated by ", ", in declaration order. */
    static String validNames() {
        return Arrays.stream(values()).map(Enum::name).collect(Collectors.joining(", "));
    }
}
