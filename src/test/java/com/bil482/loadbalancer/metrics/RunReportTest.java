package com.bil482.loadbalancer.metrics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.OptionalDouble;
import org.junit.jupiter.api.Test;

class RunReportTest {
    @Test
    void copiesSharesAndRetainsConfigurationAndFaultValues() {
        Map<String, Double> shares = new LinkedHashMap<>();
        shares.put("S2", 100.0);
        RunReport report = create("EQUAL", 1, 1, 1, shares);
        shares.clear();
        assertEquals(Map.of("S2", 100.0), report.backendShares());
        assertEquals("EQUAL", report.scenario());
        assertEquals("ROUND_ROBIN", report.strategy());
        assertEquals("POLLING", report.monitor());
        assertEquals(42, report.seed());
        assertEquals(500, report.detectionMs().orElseThrow());
        assertEquals(10000, report.recoveryMs().orElseThrow());
    }

    @Test
    void rejectsMalformedRows() {
        assertThrows(IllegalArgumentException.class, () -> create(" ", 1, 1, 1, Map.of()));
        assertThrows(IllegalArgumentException.class, () -> create("EQUAL", -1, 1, 1, Map.of()));
        assertThrows(IllegalArgumentException.class, () -> create("EQUAL", 2, 1, 1, Map.of()));
        assertThrows(IllegalArgumentException.class, () -> create("EQUAL", 1, 1, Double.NaN, Map.of()));
        assertThrows(IllegalArgumentException.class, () -> create("EQUAL", 1, 1, 1, Map.of("S1", 101.0)));
    }

    private RunReport create(String scenario, long requests, long succeeded, double latency,
                             Map<String, Double> shares) {
        return new RunReport(scenario, "ROUND_ROBIN", "POLLING", 42, requests,
                latency, latency, latency, latency, 1, succeeded, 0, 0, 0,
                100, 1, OptionalDouble.of(500), OptionalDouble.of(10000), 0, 4, shares);
    }
}
