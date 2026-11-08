package com.bil482.loadbalancer.balancer.strategy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.bil482.loadbalancer.core.Outcome;
import com.bil482.loadbalancer.core.Request;
import com.bil482.loadbalancer.health.EventBus;
import com.bil482.loadbalancer.health.RequestCompletedEvent;
import com.bil482.loadbalancer.server.Backend;
import java.util.List;
import java.util.Locale;
import java.util.SplittableRandom;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

class StrategyTypeTest {

    private final EventBus bus = new EventBus();
    private final StrategyDependencies deps = new StrategyDependencies(new SplittableRandom(42), bus);

    @Test
    void hasTheFiveStrategiesInOrder() {
        assertEquals("ROUND_ROBIN, WEIGHTED_ROUND_ROBIN, LEAST_CONNECTIONS, RANDOM, ADAPTIVE",
                StrategyType.validNames());
    }

    @ParameterizedTest
    @EnumSource(StrategyType.class)
    void createsAStrategyWithTheSameName(StrategyType type) {
        assertEquals(type.name(), type.create(deps).name());
    }

    @ParameterizedTest
    @EnumSource(StrategyType.class)
    void everyCreateReturnsANewInstance(StrategyType type) {
        // UC-02 3a: selecting the same strategy again resets its state.
        assertNotSame(type.create(deps), type.create(deps));
    }

    @Test
    void createsTheRightClasses() {
        assertInstanceOf(RoundRobinStrategy.class, StrategyType.ROUND_ROBIN.create(deps));
        assertInstanceOf(WeightedRoundRobinStrategy.class, StrategyType.WEIGHTED_ROUND_ROBIN.create(deps));
        assertInstanceOf(LeastConnectionsStrategy.class, StrategyType.LEAST_CONNECTIONS.create(deps));
        assertInstanceOf(RandomStrategy.class, StrategyType.RANDOM.create(deps));
        assertInstanceOf(AdaptiveStrategy.class, StrategyType.ADAPTIVE.create(deps));
    }

    @Test
    void adaptiveIsSubscribedToCompletions() {
        AdaptiveStrategy adaptive = (AdaptiveStrategy) StrategyType.ADAPTIVE.create(deps);
        bus.publish(new RequestCompletedEvent(1.0, "s1", 0.3, Outcome.SUCCESS));
        assertEquals(0.3, adaptive.latencyEstimate(TestBackend.of("s1")), 1e-12);
    }

    @Test
    void randomUsesTheSeededStream() {
        // Same seed, same choices (SRS PF-6).
        LoadBalancingStrategy a = StrategyType.RANDOM.create(new StrategyDependencies(new SplittableRandom(7), bus));
        LoadBalancingStrategy b = StrategyType.RANDOM.create(new StrategyDependencies(new SplittableRandom(7), bus));
        List<Backend> three = List.of(TestBackend.of("s1"), TestBackend.of("s2"), TestBackend.of("s3"));
        Request request = new Request("r", 0.0, 1, 1.0);
        for (int i = 0; i < 100; i++) {
            assertEquals(a.select(request, three).orElseThrow().id(), b.select(request, three).orElseThrow().id());
        }
    }

    @ParameterizedTest
    @EnumSource(StrategyType.class)
    void fromNameIgnoresCase(StrategyType type) {
        assertEquals(type, StrategyType.fromName(type.name()));
        assertEquals(type, StrategyType.fromName(type.name().toLowerCase(Locale.ROOT)));
        assertEquals(type, StrategyType.fromName(" " + type.name() + " "));
    }

    @Test
    void fromNameWorksOnATurkishLocaleMachine() {
        // NFR-PO1: on a Turkish-locale machine "i" would upper-case to a dotted capital I.
        Locale before = Locale.getDefault();
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"));
            assertEquals(StrategyType.LEAST_CONNECTIONS, StrategyType.fromName("least_connections"));
        } finally {
            Locale.setDefault(before);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"FASTEST", "", "ROUNDROBIN"})
    void unknownNameListsTheFiveValidNames(String name) {
        // UC-02 2a, NFR-U1, AT-06
        IllegalArgumentException e =
                assertThrows(IllegalArgumentException.class, () -> StrategyType.fromName(name));
        assertEquals("Unknown strategy '" + name + "'. Valid values: "
                + "ROUND_ROBIN, WEIGHTED_ROUND_ROBIN, LEAST_CONNECTIONS, RANDOM, ADAPTIVE", e.getMessage());
    }

    @Test
    void rejectsNulls() {
        assertThrows(NullPointerException.class, () -> StrategyType.fromName(null));
        for (StrategyType type : StrategyType.values()) {
            assertThrows(NullPointerException.class, () -> type.create(null));
        }
        assertThrows(NullPointerException.class, () -> new StrategyDependencies(null, bus));
        assertThrows(NullPointerException.class, () -> new StrategyDependencies(new SplittableRandom(1), null));
    }
}
