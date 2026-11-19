package com.bil482.loadbalancer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bil482.loadbalancer.experiment.ScenarioType;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * AT-22 (SRS NFR-R2, NFR-R3, SDD 17.2), CLI part: the full matrix and a set of invalid
 * inputs end without an unhandled exception. The other half, that a failing run does not
 * stop the others, is in experiment/AT22FailingRunIsolationTest because it needs the
 * ScenarioRunner test seam.
 */
class AT22RobustnessTest {

    @Test
    void fullMatrixCompletesWithoutAFailedRun() throws IOException {
        Path out = Files.createTempDirectory("at22");
        CliAcceptanceSupport.Result r = CliAcceptanceSupport.run("--scenario", "ALL", "--strategy", "ALL",
                "--monitor", "ALL", "--requests", "300", "--seeds", "2", "--out", out.toString());

        assertEquals(App.OK, r.code(), r.err());
        assertEquals("", r.err());
        assertFalse(r.out().contains("FAILED run:"), r.out());
        // 5 scenarios x 5 strategies x 2 monitors x 2 seeds
        assertTrue(r.out().contains("run 100/100"), r.out());
        try (Stream<Path> files = Files.list(out)) {
            assertEquals((long) ScenarioType.values().length, files.count(), "one CSV per scenario");
        }
    }

    @Test
    void invalidInputsExitWithTwoAndRunNothing() {
        List<String[]> invalid = List.of(
                new String[]{"--scenario", "PEAK"}, new String[]{"--scenario", ""},
                new String[]{"--strategy", "FASTEST"}, new String[]{"--monitor", "PUSH"},
                new String[]{"--requests", "0"}, new String[]{"--requests", "-5"},
                new String[]{"--requests", "1000001"}, new String[]{"--requests", "1e3"},
                new String[]{"--requests", "99999999999999999999"}, new String[]{"--requests", "abc"},
                new String[]{"--seeds", "0"}, new String[]{"--seeds", "1001"}, new String[]{"--seeds", "2.5"},
                new String[]{"--seeds"}, new String[]{"--requests", "--seeds", "1"},
                new String[]{"--seeds", "2", "--seeds", "3"}, new String[]{"--speed", "1"},
                new String[]{"scenario", "EQUAL"}, new String[]{"-h"}, new String[]{"--scenario="});
        for (String[] args : invalid) {
            String call = String.join(" ", args);
            CliAcceptanceSupport.Result r = CliAcceptanceSupport.run(args); // throws if unhandled
            assertEquals(2, r.code(), call);
            assertFalse(r.err().isBlank(), call + ": an explanation is printed");
            assertFalse(r.err().contains("Exception"), call + ": " + r.err());
            assertEquals("", r.out(), call + ": nothing is run");
        }
    }
}