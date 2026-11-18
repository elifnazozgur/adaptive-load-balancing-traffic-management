package com.bil482.loadbalancer;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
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
import java.util.Locale;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Issue #88: the command-line interface (SRS UC-04, UI-1–UI-5, NFR-U1, NFR-R1, NFR-PO1). */
class AppTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-11-20T14:03:11Z"), ZoneOffset.UTC);

    @TempDir
    Path tmp;

    private record Result(int code, String out, String err) { }

    private static Result run(String... args) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ByteArrayOutputStream err = new ByteArrayOutputStream();
        try (PrintStream o = new PrintStream(out, true, StandardCharsets.UTF_8);
             PrintStream e = new PrintStream(err, true, StandardCharsets.UTF_8)) {
            int code = App.run(args, o, e, CLOCK);
            return new Result(code, out.toString(StandardCharsets.UTF_8), err.toString(StandardCharsets.UTF_8));
        }
    }

    private static List<Path> csvFiles(Path dir) throws IOException {
        try (Stream<Path> files = Files.list(dir)) {
            return files.sorted().toList();
        }
    }

    @Test
    void helpListsEveryOptionWithValuesAndDefaults() {
        Result r = run("--help");
        assertEquals(App.OK, r.code());
        for (String option : List.of("--scenario", "--strategy", "--requests", "--seeds", "--monitor", "--out",
                "--help", "default: EQUAL", "default: ALL", "default: 100000", "default: 5", "default: POLLING",
                "default: results", "HETEROGENEOUS", "LEAST_CONNECTIONS", "HEARTBEAT")) {
            assertTrue(r.out().contains(option), option);
        }
    }

    @Test
    void unknownStrategyListsTheValidNamesAndExitsWithTwo() {
        Result r = run("--strategy", "FASTEST", "--out", tmp.toString());
        assertEquals(App.INVALID_OPTION, r.code());
        assertTrue(r.err().contains("Unknown strategy 'FASTEST'. Valid values: ROUND_ROBIN, "
                + "WEIGHTED_ROUND_ROBIN, LEAST_CONNECTIONS, RANDOM, ADAPTIVE"), r.err());
        assertEquals("", r.out(), "nothing is run");
    }

    @Test
    void otherInvalidInputExitsWithTwo() {
        for (String[] args : List.of(new String[]{"--scenario", "PEAK"}, new String[]{"--monitor", "PUSH"},
                new String[]{"--requests", "0"}, new String[]{"--requests", "abc"},
                new String[]{"--requests", "1000001"}, new String[]{"--seeds", "-1"}, new String[]{"--seeds"},
                new String[]{"--speed", "1"}, new String[]{"--seeds", "2", "--seeds", "3"})) {
            Result r = run(args);
            assertEquals(App.INVALID_OPTION, r.code(), String.join(" ", args));
            assertTrue(r.err().contains("Valid") || r.err().contains("more than once"), r.err());
        }
    }

    @Test
    void runWritesOneCsvRowPerRunAndPrintsTheSummary() throws IOException {
        Result r = run("--scenario", "EQUAL", "--strategy", "ROUND_ROBIN", "--requests", "500", "--seeds", "2",
                "--out", tmp.toString());
        assertEquals(App.OK, r.code(), r.err());
        assertTrue(r.out().contains("run 1/2  EQUAL  ROUND_ROBIN  seed 42"));
        assertTrue(r.out().contains("run 2/2  EQUAL  ROUND_ROBIN  seed 43"));
        assertTrue(r.out().contains("Scenario"));
        assertTrue(r.out().contains("Wall-clock time"));

        List<Path> files = csvFiles(tmp);
        assertEquals(List.of(tmp.resolve("2026-11-20T14-03-11_EQUAL.csv")), files);
        List<String> lines = Files.readAllLines(files.get(0));
        assertEquals(3, lines.size(), "header + one row per run");
        assertTrue(lines.get(1).startsWith("EQUAL,ROUND_ROBIN,POLLING,42,500,"));
        assertTrue(r.out().contains("Results written to " + files.get(0)));
    }

    @Test
    void scenarioAllWritesOneFilePerScenarioAndPrintsTheDurationNote() throws IOException {
        Result r = run("--scenario", "all", "--strategy", "random", "--requests", "200", "--seeds", "1",
                "--out", tmp.toString());
        assertEquals(App.OK, r.code(), r.err());
        assertTrue(r.out().contains("--requests is ignored"));
        assertEquals(5, csvFiles(tmp).size());
    }

    @Test
    void sameOptionsGiveByteIdenticalCsvUnderAnyLocale() throws IOException {
        Locale previous = Locale.getDefault();
        try {
            Locale.setDefault(Locale.US);
            Result us = run("--scenario", "HOT_SPOT", "--strategy", "ALL", "--requests", "300", "--seeds", "2",
                    "--out", tmp.resolve("us").toString());
            Locale.setDefault(Locale.forLanguageTag("tr-TR"));
            Result tr = run("--scenario", "HOT_SPOT", "--strategy", "ALL", "--requests", "300", "--seeds", "2",
                    "--out", tmp.resolve("tr").toString());
            assertEquals(App.OK, us.code());
            assertEquals(App.OK, tr.code());
            assertArrayEquals(Files.readAllBytes(csvFiles(tmp.resolve("us")).get(0)),
                    Files.readAllBytes(csvFiles(tmp.resolve("tr")).get(0)));
            assertEquals(us.out().replace(tmp.resolve("us").toString(), ""),
                    tr.out().replace(tmp.resolve("tr").toString(), ""));
        } finally {
            Locale.setDefault(previous);
        }
    }

    @Test
    void unwritableOutputExitsWithThreeAndStillPrintsTheSummary() throws IOException {
        Path file = Files.writeString(tmp.resolve("not-a-directory"), "x");
        Result r = run("--strategy", "ROUND_ROBIN", "--requests", "100", "--seeds", "1", "--out", file.toString());
        assertEquals(App.OUTPUT_NOT_WRITABLE, r.code());
        assertTrue(r.out().contains("EQUAL           ROUND_ROBIN"), r.out());
        assertTrue(r.err().contains("Cannot write to output directory"), r.err());
    }
}
