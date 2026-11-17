package com.bil482.loadbalancer.metrics;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.OptionalDouble;

/**
 * Writes run reports as CSV, one row per run (SRS UC-04 step 6, §5.5.4).
 *
 * <p>Format: RFC 4180, UTF-8, comma separator, header row, CRLF line endings. Times in
 * milliseconds with three decimals; rates and percentages with two; the fairness index with
 * four. {@code detection_ms} and {@code recovery_ms} are empty when the run had no failure.
 *
 * <p>Design decisions:
 * <ul>
 *   <li>One file holds one scenario, because the file name contains the scenario
 *       ({@code results/<timestamp>_<scenario>.csv}) and the {@code share_*} columns depend
 *       on that scenario's backends. Mixed scenarios or backends are rejected.</li>
 *   <li>Numbers are formatted with {@link Locale#ROOT} and lines end with CRLF on every
 *       operating system, so the same runs give byte-identical files under any locale and
 *       OS (AT-13, AT-19; NFR-R1, NFR-PO1).</li>
 *   <li>Wall-clock time is never written; it appears only in the file name.</li>
 * </ul>
 */
public final class CsvExporter {

    static final String LINE_END = "\r\n";

    private static final List<String> FIXED_COLUMNS = List.of(
            "scenario", "strategy", "monitor", "seed", "requests",
            "avg_ms", "p50_ms", "p95_ms", "p99_ms", "throughput_rps",
            "succeeded", "failed", "timed_out", "rejected",
            "availability_pct", "fairness", "detection_ms", "recovery_ms",
            "failed_before_detection", "monitoring_msgs");

    /**
     * Design decision: hyphens instead of colons in the time, because Windows does not allow
     * a colon in a file name (SRS example: {@code 2026-11-20T14-03-11_HETEROGENEOUS.csv}).
     */
    private static final DateTimeFormatter FILE_TIME =
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH-mm-ss", Locale.ROOT);

    private CsvExporter() {
    }


    /**
     * Writes the reports of one scenario to {@code file} as UTF-8 without a byte order mark,
     * creating missing parent directories and replacing an existing file (UC-04 step 6).
     *
     * @param file    the CSV file, usually from {@link #fileFor}
     * @param reports the runs of one scenario, all with the same backends
     * @throws IOException              if the directory or file cannot be written; the
     *                                  caller reports it with exit code 3 (UC-04 6a)
     * @throws IllegalArgumentException as {@link #toCsv}; nothing is written then
     */
    public static void write(Path file, List<RunReport> reports) throws IOException {
        Objects.requireNonNull(file, "file");
        byte[] content = toCsv(reports).getBytes(StandardCharsets.UTF_8);
        Path parent = file.toAbsolutePath().getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        Files.write(file, content);
    }

    /**
     * Returns {@code <outDir>/<timestamp>_<scenario>.csv} (SRS §5.5.4).
     *
     * @param outDir    the output directory, {@code results} by default
     * @param startedAt the wall-clock start of the experiment; used only in the file name
     * @param scenario  the scenario name, for example {@code HETEROGENEOUS}
     * @return the path of the CSV file for that scenario
     * @throws IllegalArgumentException if the scenario name is not letters, digits, '_' or '-'
     */
    public static Path fileFor(Path outDir, LocalDateTime startedAt, String scenario) {
        Objects.requireNonNull(outDir, "outDir");
        Objects.requireNonNull(startedAt, "startedAt");
        Objects.requireNonNull(scenario, "scenario");
        if (!scenario.matches("[A-Za-z0-9_-]+")) {
            throw new IllegalArgumentException("scenario name cannot be used in a file name: '"
                    + scenario + "'");
        }
        return outDir.resolve(FILE_TIME.format(startedAt) + "_" + scenario + ".csv");
    }

    /**
     * Returns the whole CSV text: the header row and one row per report, in list order.
     *
     * @param reports the runs of one scenario, all with the same backends
     * @return the CSV text, every line ending with CRLF
     * @throws IllegalArgumentException if the list is empty, or the reports differ in
     *                                  scenario or in their backend identifiers
     * @throws NullPointerException     if the list or a report is {@code null}
     */
    public static String toCsv(List<RunReport> reports) {
        Objects.requireNonNull(reports, "reports");
        if (reports.isEmpty()) {
            throw new IllegalArgumentException("at least one run report is needed");
        }
        RunReport first = Objects.requireNonNull(reports.get(0), "report");
        List<String> backends = List.copyOf(first.backendShares().keySet());
        for (RunReport report : reports) {
            Objects.requireNonNull(report, "report");
            if (!report.scenario().equals(first.scenario())) {
                throw new IllegalArgumentException("one CSV file holds one scenario, found "
                        + first.scenario() + " and " + report.scenario());
            }
            if (!List.copyOf(report.backendShares().keySet()).equals(backends)) {
                throw new IllegalArgumentException("all runs must have the same backends "
                        + backends + ", found " + report.backendShares().keySet());
            }
        }
        StringBuilder csv = new StringBuilder();
        List<String> header = new ArrayList<>(FIXED_COLUMNS);
        backends.forEach(id -> header.add("share_" + id));
        appendLine(csv, header);
        for (RunReport report : reports) {
            appendLine(csv, row(report, backends));
        }
        return csv.toString();
    }

    private static List<String> row(RunReport r, List<String> backends) {
        List<String> cells = new ArrayList<>(List.of(
                r.scenario(), r.strategy(), r.monitor(),
                Long.toString(r.seed()), Long.toString(r.requests()),
                ms(r.avgMs()), ms(r.p50Ms()), ms(r.p95Ms()), ms(r.p99Ms()),
                rate(r.throughputRps()),
                Long.toString(r.succeeded()), Long.toString(r.failed()),
                Long.toString(r.timedOut()), Long.toString(r.rejected()),
                rate(r.availabilityPct()),
                String.format(Locale.ROOT, "%.4f", r.fairness()),
                ms(r.detectionMs()), ms(r.recoveryMs()),
                Long.toString(r.failedBeforeDetection()), Long.toString(r.monitoringMsgs())));
        backends.forEach(id -> cells.add(rate(r.backendShares().get(id))));
        return cells;
    }

    private static String ms(double value) {
        return String.format(Locale.ROOT, "%.3f", value);
    }

    private static String ms(OptionalDouble value) {
        // SRS §5.5.4: empty if the run had no failure.
        return value.isPresent() ? ms(value.getAsDouble()) : "";
    }

    private static String rate(double value) {
        return String.format(Locale.ROOT, "%.2f", value);
    }

    private static void appendLine(StringBuilder csv, List<String> cells) {
        for (int i = 0; i < cells.size(); i++) {
            if (i > 0) {
                csv.append(',');
            }
            csv.append(escape(cells.get(i)));
        }
        csv.append(LINE_END);
    }

    /** RFC 4180: a field with a comma, quote or line break is quoted; quotes are doubled. */
    static String escape(String field) {
        if (field.indexOf(',') < 0 && field.indexOf('"') < 0
                && field.indexOf('\r') < 0 && field.indexOf('\n') < 0) {
            return field;
        }
        return '"' + field.replace("\"", "\"\"") + '"';
    }
}