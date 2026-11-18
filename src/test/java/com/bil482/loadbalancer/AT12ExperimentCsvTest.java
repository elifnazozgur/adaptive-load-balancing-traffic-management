package com.bil482.loadbalancer;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** AT-12: UC-04 runs all five scenarios and exports every SRS §5.5.4 column. */
class AT12ExperimentCsvTest {
    @TempDir Path tmp;

    @Test
    void allScenariosStrategiesAndMonitorsProduceExactlyOneRowPerRun() throws Exception {
        var files = ExperimentAcceptanceSupport.run(tmp, "ALL", 1);
        assertEquals(5, files.size());
        Set<String> scenarios = new HashSet<>();
        for (byte[] csv : files.values()) {
            assertFalse(new String(csv, StandardCharsets.UTF_8).replace("\r\n", "").contains("\n"));
            var rows = ExperimentAcceptanceSupport.cells(csv);
            assertEquals(List.of("scenario", "strategy", "monitor", "seed", "requests", "avg_ms", "p50_ms",
                    "p95_ms", "p99_ms", "throughput_rps", "succeeded", "failed", "timed_out", "rejected",
                    "availability_pct", "fairness", "detection_ms", "recovery_ms", "failed_before_detection",
                    "monitoring_msgs", "share_S1", "share_S2", "share_S3"), List.of(rows.get(0)));
            assertEquals(11, rows.size(), "five strategies × two monitors plus header");
            Set<String> combinations = new HashSet<>();
            for (String[] row : rows.subList(1, rows.size())) {
                assertEquals(23, row.length);
                scenarios.add(row[0]);
                assertTrue(combinations.add(row[1] + ":" + row[2] + ":" + row[3]));
                assertEquals(42, Long.parseLong(row[3]));
                long outcomes = 0;
                for (int i = 10; i <= 13; i++) outcomes += Long.parseLong(row[i]);
                assertEquals(Long.parseLong(row[4]), outcomes);
                if (row[0].equals("SERVER_FAILURE") || row[0].equals("BURST")) {
                    assertTrue(Long.parseLong(row[4]) > 500, "fixed scenarios ignore --requests");
                    // The whole 100-second window contributes to successful throughput.
                    assertTrue(Double.parseDouble(row[9]) <= Long.parseLong(row[10]) / 100.0 + 0.0051);
                } else {
                    assertEquals(500, Long.parseLong(row[4]));
                    assertEquals("", row[16]);
                    assertEquals("", row[17]);
                }
                for (int i : new int[]{5, 6, 7, 8}) assertTrue(row[i].matches("\\d+\\.\\d{3}"));
                assertTrue(row[9].matches("\\d+\\.\\d{2}"));
                assertTrue(row[15].matches("\\d+\\.\\d{4}"));
            }
        }
        assertEquals(Set.of("EQUAL", "HETEROGENEOUS", "HOT_SPOT", "SERVER_FAILURE",
                "BURST"), scenarios);
    }
}
