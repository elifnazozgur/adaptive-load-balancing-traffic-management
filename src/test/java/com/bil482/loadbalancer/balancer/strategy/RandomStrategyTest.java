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
import java.util.SplittableRandom;
import org.junit.jupiter.api.Test;

class RandomStrategyTest {

    private static final Request REQUEST = new Request("r1", 0.0, 1, 1.0);
    private static final List<Backend> THREE =
            List.of(TestBackend.of("S1"), TestBackend.of("S2"), TestBackend.of("S3"));

    private static List<String> choose(RandomStrategy strategy, int times) {
        List<String> chosen = new ArrayList<>();
        for (int i = 0; i < times; i++) {
            chosen.add(strategy.select(REQUEST, THREE).orElseThrow().id());
        }
        return chosen;
    }

    @Test
    void emptyCandidateListGivesEmptyResult() {
        assertTrue(new RandomStrategy(new SplittableRandom(1)).select(REQUEST, List.of()).isEmpty());
    }

    @Test
    void sameSeedGivesTheSameChoices() {
        // SRS PF-6: runs are reproducible.
        assertEquals(choose(new RandomStrategy(new SplittableRandom(42)), 50),
                choose(new RandomStrategy(new SplittableRandom(42)), 50));
    }

    @Test
    void choicesAreUniformByChiSquareTest() {
        // AT-02 (Random): χ² test for a uniform distribution, p > 0.01.
        int requests = 10_000;
        Map<String, Integer> counts = new HashMap<>();
        for (String id : choose(new RandomStrategy(new SplittableRandom(2026)), requests)) {
            counts.merge(id, 1, Integer::sum);
        }
        double expected = requests / (double) THREE.size();
        double chiSquare = 0;
        for (Backend backend : THREE) {
            double difference = counts.getOrDefault(backend.id(), 0) - expected;
            chiSquare += difference * difference / expected;
        }
        // Critical value of the χ² distribution with 2 degrees of freedom at p = 0.01.
        assertTrue(chiSquare < 9.210, "chi-square " + chiSquare + ", counts " + counts);
    }

    @Test
    void alwaysChoosesACandidate() {
        for (String id : choose(new RandomStrategy(new SplittableRandom(7)), 1_000)) {
            assertTrue(id.equals("S1") || id.equals("S2") || id.equals("S3"), id);
        }
    }

    @Test
    void nameMatchesTheStrategyType() {
        assertEquals("RANDOM", new RandomStrategy(new SplittableRandom(1)).name());
    }

    @Test
    void rejectsNullArguments() {
        RandomStrategy strategy = new RandomStrategy(new SplittableRandom(1));
        assertThrows(NullPointerException.class, () -> new RandomStrategy(null));
        assertThrows(NullPointerException.class, () -> strategy.select(null, THREE));
        assertThrows(NullPointerException.class, () -> strategy.select(REQUEST, null));
    }
}
