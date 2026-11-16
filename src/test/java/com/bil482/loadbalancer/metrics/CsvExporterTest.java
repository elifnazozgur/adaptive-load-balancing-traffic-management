package com.bil482.loadbalancer.metrics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.OptionalDouble;
import org.junit.jupiter.api.Test;

class CsvExporterTest {

    private static final String HEADER = "scenario,strategy,monitor,seed,requests,"
            + "avg_ms,p50_ms,p95_ms,p99_ms,throughput_rps,"
            + "succeeded,failed,timed_out,rejected,"
            + "availability_pct,fairness,detection_ms,recovery_ms,"
            + "failed_before_detection,monitoring_msgs,share_S1,share_S2,share_S3\r\n";

    private static Map<String, Double> shares(double s1, double s2, double s3) {
        Map<String, Double> shares = new LinkedHashMap<>();
        shares.put("S1", s1);
        shares.put("S2", s2);
        shares.put("S3", s3);
        return shares;
    }

    private static RunReport report(String scenario, long seed, OptionalDouble detection,
                                    OptionalDouble recovery, Map<String, Double> shares) {
        return new RunReport(scenario, "ROUND_ROBIN", "POLLING", seed, 1000,
                12.3456, 10.0, 25.12345, 40.5, 239.995,
                990, 6, 3, 1,
                99.0, 0.98765, detection, recovery,
                4, 120, shares);
    }

    private static RunReport report(String scenario, long seed) {
        return report(scenario, seed, OptionalDouble.empty(), OptionalDouble.empty(),
                shares(33.333, 33.333, 33.334));
    }

    @Test
    void writesTheHeaderAndOneRowPerRunWithTheSrsDecimals() {
        RunReport failure = report("SERVER_FAILURE", 42, OptionalDouble.of(1250.0),
                OptionalDouble.of(10500.12345), shares(50.0, 0.0, 50.0));

        String csv = CsvExporter.toCsv(List.of(failure));

        assertEquals(HEADER
                + "SERVER_FAILURE,ROUND_ROBIN,POLLING,42,1000,"
                + "12.346,10.000,25.123,40.500,240.00,"
                + "990,6,3,1,"
                + "99.00,0.9877,1250.000,10500.123,"
                + "4,120,50.00,0.00,50.00\r\n", csv);
    }

    @Test
    void detectionAndRecoveryAreEmptyWhenThereWasNoFailure() {
        String csv = CsvExporter.toCsv(List.of(report("EQUAL", 1)));

        assertEquals(HEADER
                + "EQUAL,ROUND_ROBIN,POLLING,1,1000,"
                + "12.346,10.000,25.123,40.500,240.00,"
                + "990,6,3,1,"
                + "99.00,0.9877,,,"
                + "4,120,33.33,33.33,33.33\r\n", csv);
    }

    @Test
    void rowsKeepTheOrderOfTheReports() {
        String csv = CsvExporter.toCsv(List.of(report("EQUAL", 7), report("EQUAL", 3)));

        String[] lines = csv.split("\r\n");
        assertEquals(3, lines.length);
        assertTrue(lines[1].startsWith("EQUAL,ROUND_ROBIN,POLLING,7,"));
        assertTrue(lines[2].startsWith("EQUAL,ROUND_ROBIN,POLLING,3,"));
    }

    @Test
    void outputDoesNotDependOnTheDefaultLocale() {
        // AT-19: a Turkish locale would write 12,346 with its default number format.
        List<RunReport> reports = List.of(report("EQUAL", 1));
        String expected = CsvExporter.toCsv(reports);
        Locale original = Locale.getDefault();
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"));
            assertEquals(expected, CsvExporter.toCsv(reports));
        } finally {
            Locale.setDefault(original);
        }
    }

    @Test
    void reportsOfDifferentScenariosAreRejected() {
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> CsvExporter.toCsv(List.of(report("EQUAL", 1), report("BURST", 1))));

        assertEquals("one CSV file holds one scenario, found EQUAL and BURST", error.getMessage());
    }

    @Test
    void reportsWithDifferentBackendsAreRejected() {
        Map<String, Double> twoBackends = new LinkedHashMap<>();
        twoBackends.put("S1", 50.0);
        twoBackends.put("S2", 50.0);
        RunReport other = report("EQUAL", 2, OptionalDouble.empty(), OptionalDouble.empty(), twoBackends);

        assertThrows(IllegalArgumentException.class,
                () -> CsvExporter.toCsv(List.of(report("EQUAL", 1), other)));
    }

    @Test
    void emptyOrMissingReportsAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> CsvExporter.toCsv(List.of()));
        assertThrows(NullPointerException.class, () -> CsvExporter.toCsv(null));
    }

    @Test
    void fieldsWithCommasQuotesOrLineBreaksAreQuoted() {
        assertEquals("EQUAL", CsvExporter.escape("EQUAL"));
        assertEquals("\"a,b\"", CsvExporter.escape("a,b"));
        assertEquals("\"say \"\"hi\"\"\"", CsvExporter.escape("say \"hi\""));
        assertEquals("\"two\nlines\"", CsvExporter.escape("two\nlines"));
    }
}