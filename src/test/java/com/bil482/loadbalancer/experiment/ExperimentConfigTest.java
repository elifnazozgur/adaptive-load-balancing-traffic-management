package com.bil482.loadbalancer.experiment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.bil482.loadbalancer.balancer.strategy.AdaptiveStrategy;
import com.bil482.loadbalancer.balancer.strategy.StrategyType;
import com.bil482.loadbalancer.resilience.CircuitBreakerConfig;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class ExperimentConfigTest {

    private static ExperimentConfig config(List<Long> seeds, long requests) {
        return new ExperimentConfig(List.of(ScenarioType.EQUAL, ScenarioType.BURST),
                List.of(StrategyType.values()), List.of(MonitorType.POLLING), seeds, requests,
                SimulationParameters.DEFAULTS);
    }

    @Test
    void runCountIsTheProductOfAllDimensions() {
        assertEquals(2 * 5 * 1 * 3, config(List.of(1L, 2L, 3L), 1000).runCount());
    }

    @Test
    void listsAreCopied() {
        List<Long> seeds = new ArrayList<>(List.of(1L, 2L));
        ExperimentConfig c = config(seeds, 10);
        seeds.add(3L);
        assertEquals(List.of(1L, 2L), c.seeds());
        assertThrows(UnsupportedOperationException.class, () -> c.seeds().add(4L));
    }

    @Test
    void rejectsEmptyListsDuplicatesAndOutOfRangeRequests() {
        assertThrows(IllegalArgumentException.class, () -> config(List.of(), 10));
        assertThrows(IllegalArgumentException.class, () -> config(List.of(1L, 1L), 10));
        assertThrows(IllegalArgumentException.class, () -> config(List.of(1L), 0));
        assertThrows(IllegalArgumentException.class, () -> config(List.of(1L), 1_000_001));
        assertEquals(1_000_000, config(List.of(1L), 1_000_000).requests());
    }

    @Test
    void defaultsMatchSrsSection551() {
        SimulationParameters p = SimulationParameters.DEFAULTS;
        assertEquals(0.5, p.probeInterval());
        assertEquals(0.2, p.probeTimeout());
        assertEquals(0.5, p.heartbeatInterval());
        assertEquals(1.5, p.heartbeatTimeout());
        assertEquals(2.0, p.requestTimeout());
        assertEquals(100, p.queueLimit());
        assertEquals(2, p.maxRetries());
        assertEquals(new CircuitBreakerConfig(5, 2.0), p.circuitBreaker());
        assertEquals(10.0, p.slowStartWindow());
        assertEquals(0.5, p.degradedAdmission());
        assertEquals(0.1, p.recoveringInitialAdmission());
        assertEquals(AdaptiveStrategy.ALPHA, p.ewmaAlpha());
        assertEquals(0.2, p.ewmaAlpha());
        assertEquals(5, p.seedsPerConfiguration());
    }

    @Test
    void sweepCopiesChangeOnlyTheirInterval() {
        SimulationParameters p = SimulationParameters.DEFAULTS.withProbeInterval(0.25).withHeartbeatInterval(2.0);
        assertEquals(0.25, p.probeInterval());
        assertEquals(2.0, p.heartbeatInterval());
        assertEquals(SimulationParameters.DEFAULTS.withProbeInterval(0.25).withHeartbeatInterval(2.0), p);
        assertEquals(6.0, p.withHeartbeatTimeout(6.0).heartbeatTimeout());
        assertEquals(2.0, p.withHeartbeatTimeout(6.0).heartbeatInterval());
        assertEquals(SimulationParameters.DEFAULTS.requestTimeout(), p.requestTimeout());
        assertThrows(IllegalArgumentException.class, () -> SimulationParameters.DEFAULTS.withProbeInterval(0.0));
    }
}
