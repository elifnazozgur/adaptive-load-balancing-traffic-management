package com.bil482.loadbalancer.experiment;

import com.bil482.loadbalancer.metrics.RunReport;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.function.ToDoubleFunction;

/**
 * The console summary table of SRS UI-3 and UC-04 step 6: one row per scenario × strategy
 * (× monitor), mean ± standard deviation over the seeds of the completed runs.
 *
 * <p>Design decisions:
 * <ul>
 *   <li>The standard deviation is the sample standard deviation (divided by n − 1); it is
 *       0 for a single seed.</li>
 *   <li>{@code Failed %} is the share of requests without SUCCESS: 100 − availability.</li>
 *   <li>Failed runs are left out of the means and listed below the table with their
 *       error (NFR-R3).</li>
 * </ul>
 */
public final class Summary {

    /** Mean and sample standard deviation of one column. */
    public record Stat(double mean, double sd) {

        public static Stat of(List<RunReport> reports, ToDoubleFunction<RunReport> column) {
            int n = reports.size();
            double mean = reports.stream().mapToDouble(column).sum() / n;
            if (n < 2) {
                return new Stat(mean, 0.0);
            }
            double squares = reports.stream().mapToDouble(r -> {
                double d = column.applyAsDouble(r) - mean;
                return d * d;
            }).sum();
            return new Stat(mean, Math.sqrt(squares / (n - 1)));
        }
    }

    /** One table row. */
    public record Row(String scenario, String strategy, String monitor, int runs,
                      Stat avgMs, Stat p95Ms, Stat throughputRps, Stat failedPct, Stat fairness) { }

    private Summary() { }

    /** Groups the completed runs by scenario, strategy and monitor, in run order. */
    public static List<Row> rows(List<RunResult> results) {
        Map<List<String>, List<RunReport>> groups = new LinkedHashMap<>();
        for (RunResult result : Objects.requireNonNull(results, "results")) {
            result.report().ifPresent(r -> groups.computeIfAbsent(
                    List.of(r.scenario(), r.strategy(), r.monitor()), k -> new ArrayList<>()).add(r));
        }
        List<Row> rows = new ArrayList<>();
        groups.forEach((key, reports) -> rows.add(new Row(key.get(0), key.get(1), key.get(2), reports.size(),
                Stat.of(reports, RunReport::avgMs), Stat.of(reports, RunReport::p95Ms),
                Stat.of(reports, RunReport::throughputRps), Stat.of(reports, r -> 100.0 - r.availabilityPct()),
                Stat.of(reports, RunReport::fairness))));
        return rows;
    }

    /**
     * Formats the table with {@link Locale#ROOT}, so the output does not depend on the system
     * locale (NFR-PO1).
     *
     * @param showMonitor whether to add a monitor column
     */
    public static String format(List<RunResult> results, boolean showMonitor) {
        StringBuilder text = new StringBuilder();
        String nl = System.lineSeparator();
        text.append(String.format(Locale.ROOT, "%-15s %-21s%s %-21s %-21s %-21s %-17s %-19s",
                "Scenario", "Strategy", showMonitor ? String.format(Locale.ROOT, " %-10s", "Monitor") : "",
                "Avg ms", "P95 ms", "Thr req/s", "Failed %", "Fairness").stripTrailing()).append(nl);
        for (Row row : rows(results)) {
            text.append(String.format(Locale.ROOT, "%-15s %-21s%s %-21s %-21s %-21s %-17s %s",
                    row.scenario(), row.strategy(),
                    showMonitor ? String.format(Locale.ROOT, " %-10s", row.monitor()) : "",
                    stat(row.avgMs(), "%.3f"), stat(row.p95Ms(), "%.3f"), stat(row.throughputRps(), "%.2f"),
                    stat(row.failedPct(), "%.2f"), stat(row.fairness(), "%.4f"))).append(nl);
        }
        for (RunResult result : results) {
            result.error().ifPresent(error -> text.append(String.format(Locale.ROOT,
                    "FAILED run: %s %s %s seed %d: %s", result.spec().scenario().name(),
                    result.spec().strategy().name(), result.spec().monitor().name(), result.spec().seed(), error))
                    .append(nl));
        }
        return text.toString();
    }

    private static String stat(Stat s, String number) {
        // ASCII "+/-" instead of "±": a Windows console with a non-UTF-8 code page prints "?".
        return String.format(Locale.ROOT, number + " +/- " + number, s.mean(), s.sd());
    }
}
