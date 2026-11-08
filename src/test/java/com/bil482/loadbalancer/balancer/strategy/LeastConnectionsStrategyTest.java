package com.bil482.loadbalancer.balancer.strategy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bil482.loadbalancer.core.Request;
import com.bil482.loadbalancer.server.Backend;
import java.util.List;
import org.junit.jupiter.api.Test;

class LeastConnectionsStrategyTest {

    private static final Request REQUEST = new Request("r1", 0.0, 1, 1.0);

    private final LeastConnectionsStrategy strategy = new LeastConnectionsStrategy();

    private static Backend withConnections(String id, int activeConnections) {
        return new TestBackend(id, 1, 1, activeConnections);
    }

    @Test
    void emptyCandidateListGivesEmptyResult() {
        assertTrue(strategy.select(REQUEST, List.of()).isEmpty());
    }

    @Test
    void choosesTheBackendWithTheFewestConnections() {
        // AT-02 (LC)
        List<Backend> backends = List.of(
                withConnections("S1", 4), withConnections("S2", 1), withConnections("S3", 7));

        assertEquals("S2", strategy.select(REQUEST, backends).orElseThrow().id());
    }

    @Test
    void choosesTheFewestWhereverItIsInTheList() {
        List<Backend> backends = List.of(
                withConnections("S1", 3), withConnections("S2", 2), withConnections("S3", 0));

        assertEquals("S3", strategy.select(REQUEST, backends).orElseThrow().id());
    }

    @Test
    void tieGoesToTheFirstCandidate() {
        List<Backend> backends = List.of(
                withConnections("S1", 5), withConnections("S2", 2), withConnections("S3", 2));

        assertEquals("S2", strategy.select(REQUEST, backends).orElseThrow().id());
    }

    @Test
    void followsTheCurrentConnectionCounts() {
        assertEquals("S1", strategy.select(REQUEST,
                List.of(withConnections("S1", 0), withConnections("S2", 1))).orElseThrow().id());
        assertEquals("S2", strategy.select(REQUEST,
                List.of(withConnections("S1", 2), withConnections("S2", 1))).orElseThrow().id());
    }

    @Test
    void nameMatchesTheStrategyType() {
        assertEquals("LEAST_CONNECTIONS", strategy.name());
    }

    @Test
    void rejectsNullArguments() {
        assertThrows(NullPointerException.class,
                () -> strategy.select(null, List.of(withConnections("S1", 0))));
        assertThrows(NullPointerException.class, () -> strategy.select(REQUEST, null));
    }
}
