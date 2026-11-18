package com.bil482.loadbalancer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Shared CLI boundary for UC-04 acceptance checks; never reads wall-clock metrics. */
final class ExperimentAcceptanceSupport {
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-11-18T12:00:00Z"), ZoneOffset.UTC);

    private ExperimentAcceptanceSupport() { }

    static Map<String, byte[]> run(Path out, String scenario, int seeds) throws IOException {
        ByteArrayOutputStream stdout = new ByteArrayOutputStream();
        ByteArrayOutputStream stderr = new ByteArrayOutputStream();
        try (PrintStream o = new PrintStream(stdout, true, StandardCharsets.UTF_8);
             PrintStream e = new PrintStream(stderr, true, StandardCharsets.UTF_8)) {
            int code = App.run(new String[]{"--scenario", scenario, "--strategy", "ALL", "--monitor", "ALL",
                    "--requests", "500", "--seeds", Integer.toString(seeds), "--out", out.toString()}, o, e, CLOCK);
            assertEquals(0, code, stderr.toString(StandardCharsets.UTF_8));
        }
        assertFalse(stdout.toString(StandardCharsets.UTF_8).contains("FAILED run:"), stdout.toString());
        Map<String, byte[]> files = new LinkedHashMap<>();
        try (var paths = Files.list(out)) {
            for (Path file : paths.sorted().toList()) {
                files.put(file.getFileName().toString(), Files.readAllBytes(file));
            }
        }
        return files;
    }

    static List<String[]> cells(byte[] csv) {
        // Generated identifiers are enums/S1..S3 and contain no CSV metacharacters.
        // General escaping is independently covered by CsvExporterTest.
        return new String(csv, StandardCharsets.UTF_8).lines().map(s -> s.split(",", -1)).toList();
    }
}
