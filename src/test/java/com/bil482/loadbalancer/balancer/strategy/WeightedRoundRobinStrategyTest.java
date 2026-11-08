package com.bil482.loadbalancer.balancer.strategy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bil482.loadbalancer.core.Request;
import com.bil482.loadbalancer.server.Backend;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class WeightedRoundRobinStrategyTest {

    private static final Request REQUEST = new Request("r1", 0.0, 1, 1.0);
    private static final List<Backend> FIVE_ONE_ONE = List.of(
            new TestBackend("A", 5, 1, 0), new TestBackend("B", 1, 1, 0), new TestBackend("C", 1, 1, 0));

    private final WeightedRoundRobinStrategy strategy = new WeightedRoundRobinStrategy();

    private List<String> choose(int times, List<Backend> candidates) {
        List<String> chosen = new ArrayList<>();
        for (int i = 0; i < times; i++) {
            chosen.add(strategy.select(REQUEST, candidates).orElseThrow().id());
        }
        return chosen;
    }

    @Test
    void emptyCandidateListGivesEmptyResult() {
        assertTrue(strategy.select(REQUEST, List.of()).isEmpty());
    }

    @Test
    void spreadsTheTurnsOfAHeavyBackend() {
        // One cycle of total weight 7: A five times, B and C once, A never five in a row.
        assertEquals(List.of("A", "A", "B", "A", "C", "A", "A"), choose(7, FIVE_ONE_ONE));
    }

    @Test
    void repeatsTheSameCycle() {
        List<String> first = choose(7, FIVE_ONE_ONE);
        assertEquals(first, choose(7, FIVE_ONE_ONE));
    }

    @Test
    void equalWeightsBehaveLikeRoundRobin() {
        List<Backend> equal = List.of(TestBackend.of("S1"), TestBackend.of("S2"), TestBackend.of("S3"));
        assertEquals(List.of("S1", "S2", "S3", "S1", "S2", "S3"), choose(6, equal));
    }

    @Test
    void singleCandidateIsAlwaysChosen() {
        assertEquals(List.of("A", "A", "A"), choose(3, List.of(new TestBackend("A", 4, 1, 0))));
    }

    @Test
    void newInstanceStartsAFreshCycle() {
        // UC-02 3a: selecting the same strategy again creates a fresh instance.
        choose(3, FIVE_ONE_ONE);
        assertEquals("A", new WeightedRoundRobinStrategy().select(REQUEST, FIVE_ONE_ONE).orElseThrow().id());
    }

    @Test
    void nameMatchesTheStrategyType() {
        assertEquals("WEIGHTED_ROUND_ROBIN", strategy.name());
    }

    @Test
    void rejectsNullArguments() {
        assertThrows(NullPointerException.class, () -> strategy.select(null, FIVE_ONE_ONE));
        assertThrows(NullPointerException.class, () -> strategy.select(REQUEST, null));
    }
}
