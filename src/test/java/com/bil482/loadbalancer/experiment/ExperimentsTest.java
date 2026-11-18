package com.bil482.loadbalancer.experiment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Issue #89: monitoring interval sweep and breaker/retry grid (SRS §5.5.3). */
class ExperimentsTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-11-25T10:00:00Z"), ZoneOffset.UTC);

    @TempDir
    Path tmp;

    private int run(ByteArrayOutputStream out, ByteArrayOutputStream err, String... args) {
        try (PrintStream o = new PrintStream(out, true, StandardCharsets.UTF_8);
             PrintStream e = new PrintStream(err, true, StandardCharsets.UTF_8)) {
            return Experiments.run(args, o, e, CLOCK);
        }
    }

    private List<String> files() throws IOException {
        try (Stream<Path> files = Files.list(tmp)) {
            return files.map(p -> p.getFileName().toString()).sorted().toList();
        }
    }

    @Test
    void sweepHasFourIntervalsBothDetectorsAndEveryStrategy() {
        var variants = Experiments.sweep(List.of(42L, 43L));
        assertEquals(4, variants.size());
        assertEquals("SERVER_FAILURE_interval-250ms", variants.get(0).label());
        assertEquals(2 * 5 * 2, variants.get(0).specs().size());
        RunSpec spec = variants.get(3).specs().get(0);
        assertEquals(2.0, spec.parameters().probeInterval());
        assertEquals(2.0, spec.parameters().heartbeatInterval());
        assertEquals(6.0, spec.parameters().heartbeatTimeout());
        assertEquals(0.75, variants.get(0).specs().get(0).parameters().heartbeatTimeout());
        assertEquals(ScenarioType.SERVER_FAILURE, spec.scenario());
    }

    @Test
    void gridCrossesBreakerAndRetryForBothScenarios() {
        var variants = Experiments.grid(List.of(42L));
        assertEquals(8, variants.size());
        assertEquals("SERVER_FAILURE_breaker-on_retry-on", variants.get(0).label());
        assertEquals("BURST_breaker-off_retry-off", variants.get(7).label());
        RunSpec off = variants.get(3).specs().get(0);
        assertEquals(false, off.circuitBreaker());
        assertEquals(false, off.retry());
    }

    @Test
    void gridWritesOneCsvPerVariantAndPrintsTheTable() throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ByteArrayOutputStream err = new ByteArrayOutputStream();
        int code = run(out, err, "grid", "--seeds", "1", "--out", tmp.toString());
        String text = out.toString(StandardCharsets.UTF_8);

        assertEquals(0, code, err.toString(StandardCharsets.UTF_8));
        assertEquals(8, files().size());
        assertTrue(files().contains("2026-11-25T10-00-00_BURST_breaker-off_retry-on.csv"), files().toString());
        assertTrue(text.contains("Failed before detect"));
        assertTrue(text.contains("run 40/40"));
    }

    @Test
    void invalidArgumentsExitWithTwo() {
        for (String[] args : List.of(new String[0], new String[]{"matrix"}, new String[]{"sweep", "--seeds", "0"},
                new String[]{"grid", "--seeds"}, new String[]{"grid", "--speed", "1"})) {
            ByteArrayOutputStream err = new ByteArrayOutputStream();
            assertEquals(2, run(new ByteArrayOutputStream(), err, args), String.join(" ", args));
            assertTrue(err.toString(StandardCharsets.UTF_8).contains("Usage: Experiments sweep|grid"));
        }
    }
}
