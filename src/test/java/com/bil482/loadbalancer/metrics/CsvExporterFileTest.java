package com.bil482.loadbalancer.metrics;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.OptionalDouble;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class CsvExporterFileTest {

    @TempDir
    Path dir;

    private static RunReport report(String scenario, long seed) {
        return new RunReport(scenario, "ROUND_ROBIN", "POLLING", seed, 10,
                1.0, 1.0, 1.0, 1.0, 10.0, 10, 0, 0, 0, 100.0, 1.0,
                OptionalDouble.empty(), OptionalDouble.empty(), 0, 0, Map.of("S1", 100.0));
    }

    @Test
    void writesTheCsvTextAsUtf8WithoutAByteOrderMark() throws IOException {
        List<RunReport> reports = List.of(report("EQUAL", 1), report("EQUAL", 2));
        Path file = dir.resolve("run.csv");

        CsvExporter.write(file, reports);

        byte[] bytes = Files.readAllBytes(file);
        assertArrayEquals(CsvExporter.toCsv(reports).getBytes(StandardCharsets.UTF_8), bytes);
        assertEquals('s', bytes[0]);
    }

    @Test
    void sameReportsGiveByteIdenticalFiles() throws IOException {
        // AT-13: the content does not depend on when or where it is written.
        List<RunReport> reports = List.of(report("EQUAL", 42));
        Path first = dir.resolve("first.csv");
        Path second = dir.resolve("second.csv");

        CsvExporter.write(first, reports);
        CsvExporter.write(second, reports);

        assertArrayEquals(Files.readAllBytes(first), Files.readAllBytes(second));
    }

    @Test
    void createsMissingDirectoriesAndReplacesAnExistingFile() throws IOException {
        Path file = dir.resolve("results").resolve("nested").resolve("run.csv");

        CsvExporter.write(file, List.of(report("EQUAL", 1), report("EQUAL", 2)));
        CsvExporter.write(file, List.of(report("EQUAL", 3)));

        assertEquals(2, Files.readAllLines(file).size());
    }

    @Test
    void invalidReportsWriteNothing() {
        Path file = dir.resolve("mixed.csv");

        assertThrows(IllegalArgumentException.class,
                () -> CsvExporter.write(file, List.of(report("EQUAL", 1), report("BURST", 1))));
        assertFalse(Files.exists(file));
    }

    @Test
    void fileNameHasTheStartTimeAndTheScenario() {
        Path file = CsvExporter.fileFor(Path.of("results"),
                LocalDateTime.of(2026, 11, 20, 14, 3, 11), "HETEROGENEOUS");

        assertEquals(Path.of("results", "2026-11-20T14-03-11_HETEROGENEOUS.csv"), file);
    }

    @Test
    void scenarioNamesThatAreNotSafeInAFileNameAreRejected() {
        LocalDateTime time = LocalDateTime.of(2026, 11, 20, 14, 3, 11);

        for (String name : new String[] {"", "A/B", "A:B", "..", "A B"}) {
            assertThrows(IllegalArgumentException.class,
                    () -> CsvExporter.fileFor(Path.of("results"), time, name));
        }
        assertThrows(NullPointerException.class,
                () -> CsvExporter.fileFor(Path.of("results"), time, null));
    }
}