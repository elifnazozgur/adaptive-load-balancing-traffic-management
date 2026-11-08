package com.bil482.loadbalancer.balancer.strategy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bil482.loadbalancer.core.Request;
import com.bil482.loadbalancer.server.Backend;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class RoundRobinStrategyTest {

    private static final Request REQUEST = new Request("r1", 0.0, 1, 1.0);
    private static final List<Backend> THREE =
            List.of(TestBackend.of("S1"), TestBackend.of("S2"), TestBackend.of("S3"));

    private final RoundRobinStrategy strategy = new RoundRobinStrategy();

    @Test
    void emptyCandidateListGivesEmptyResult() {
        assertTrue(strategy.select(REQUEST, List.of()).isEmpty());
    }

    @Test
    void givesCandidatesRequestsInTurn() {
        List<String> chosen = new ArrayList<>();
        for (int i = 0; i < 7; i++) {
            chosen.add(strategy.select(REQUEST, THREE).orElseThrow().id());
        }
        assertEquals(List.of("S1", "S2", "S3", "S1", "S2", "S3", "S1"), chosen);
    }

    @Test
    void perBackendCountsDifferByAtMostOne() {
        // AT-02 (RR)
        Map<String, Integer> counts = new HashMap<>();
        for (int i = 0; i < 10_001; i++) {
            counts.merge(strategy.select(REQUEST, THREE).orElseThrow().id(), 1, Integer::sum);
        }
        int max = counts.values().stream().max(Integer::compare).orElseThrow();
        int min = counts.values().stream().min(Integer::compare).orElseThrow();
        assertEquals(3, counts.size());
        assertTrue(max - min <= 1, "counts " + counts);
    }

    @Test
    void handlesAShorterCandidateList() {
        strategy.select(REQUEST, THREE);
        strategy.select(REQUEST, THREE);
        List<Backend> two = THREE.subList(0, 2);
        String chosen = strategy.select(REQUEST, two).orElseThrow().id();
        assertTrue(chosen.equals("S1") || chosen.equals("S2"));
    }

    @Test
    void newInstanceStartsAtTheFirstCandidate() {
        // UC-02 3a: selecting the same strategy again creates a fresh instance.
        strategy.select(REQUEST, THREE);
        assertEquals("S1", new RoundRobinStrategy().select(REQUEST, THREE).orElseThrow().id());
    }

    @Test
    void nameMatchesTheStrategyType() {
        assertEquals("ROUND_ROBIN", strategy.name());
    }

    @Test
    void rejectsNullArguments() {
        assertThrows(NullPointerException.class, () -> strategy.select(null, THREE));
        assertThrows(NullPointerException.class, () -> strategy.select(REQUEST, null));
    }
}
