package com.bil482.loadbalancer.experiment;

import com.bil482.loadbalancer.balancer.strategy.StrategyType;
import com.bil482.loadbalancer.metrics.CsvExporter;
import com.bil482.loadbalancer.metrics.RunReport;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.ToDoubleFunction;

/**
 * The two experiments of SRS §5.5.3, started separately from the main command line so that
 * its options stay exactly those of UI-2 (team decision, 17 Nov 2026):
 *
 * <pre>
 * java -cp target/adaptive-load-balancer.jar com.bil482.loadbalancer.experiment.Experiments sweep
 * java -cp target/adaptive-load-balancer.jar com.bil482.loadbalancer.experiment.Experiments grid
 * </pre>
 *
 * Optional: {@code --seeds N} (default 5, seeds 42, 43, ...) and {@code --out DIR}
 * (default {@code results}).
 *
 * <ul>
 *   <li><b>sweep</b>: SERVER_FAILURE with the probe and heartbeat intervals at 0.25, 0.5,
 *       1.0 and 2.0 s, both detectors; reports detection time and monitoring messages per
 *       simulated second.</li>
 *   <li><b>grid</b>: SERVER_FAILURE and BURST with circuit breaker on/off × retry on/off,
 *       same seeds; reports failed requests, requests failed before detection and
 *       availability.</li>
 * </ul>
 *
 * <p>Design decisions:
 * <ul>
 *   <li>Both experiments run all five strategies, since §5.5.3 names none.</li>
 *   <li>The CSV format of §5.5.4 has no interval, breaker or retry column, so every variant
 *       gets its own file, for example {@code <timestamp>_SERVER_FAILURE_interval-250ms.csv}
 *       or {@code <timestamp>_BURST_breaker-off_retry-on.csv}.</li>
 *   <li>In the sweep the heartbeat timeout scales with the interval (3 × interval, the
 *       ratio of the §5.5.1 defaults; team decision 18 Nov 2026), so a longer interval
 *       does not leave the timeout shorter than the interval.</li>
 *   <li>Messages per simulated second are {@code monitoring_msgs} divided by the run
 *       duration (succeeded ÷ throughput).</li>
 *   <li>Exit codes as the main command line: 0, 2 invalid arguments, 3 output not writable.</li>
 * </ul>
 */
public final class Experiments {

    /** Probe and heartbeat intervals of the sweep, in seconds (SRS §5.5.3). */
    static final List<Double> INTERVALS = List.of(0.25, 0.5, 1.0, 2.0);

    /** Heartbeat timeout as a multiple of the interval, as in the defaults 0.5 s / 1.5 s. */
    static final double HEARTBEAT_TIMEOUT_FACTOR = 3.0;

    private static final long FIRST_SEED = 42;
    private static final String USAGE = "Usage: Experiments sweep|grid [--seeds N] [--out DIR]";

    private Experiments() { }

    public static void main(String[] args) {
        System.exit(run(args, System.out, System.err, Clock.systemDefaultZone()));
    }

    /** One variant: the runs that share a CSV file. */
    record Variant(String label, List<RunSpec> specs) { }

    static int run(String[] args, PrintStream out, PrintStream err, Clock clock) {
        String experiment;
        int seedCount = SimulationParameters.DEFAULTS.seedsPerConfiguration();
        Path dir = Path.of("results");
        try {
            if (args.length == 0 || !(args[0].equalsIgnoreCase("sweep") || args[0].equalsIgnoreCase("grid"))) {
                throw new IllegalArgumentException("Unknown experiment '" + (args.length == 0 ? "" : args[0])
                        + "'. Valid values: sweep, grid");
            }
            experiment = args[0].toLowerCase(Locale.ROOT);
            for (int i = 1; i < args.length; i += 2) {
                if (i + 1 >= args.length) {
                    throw new IllegalArgumentException("Missing value for " + args[i] + ". " + USAGE);
                }
                switch (args[i].toLowerCase(Locale.ROOT)) {
                    case "--seeds" -> seedCount = seeds(args[i + 1]);
                    case "--out" -> dir = Path.of(args[i + 1]);
                    default -> throw new IllegalArgumentException("Unknown option '" + args[i]
                            + "'. Valid options: --seeds, --out");
                }
            }
        } catch (IllegalArgumentException e) {
            err.println(e.getMessage());
            err.println(USAGE);
            return 2;
        }
        List<Long> seeds = new ArrayList<>();
        for (int i = 0; i < seedCount; i++) {
            seeds.add(FIRST_SEED + i);
        }
        List<Variant> variants = experiment.equals("sweep") ? sweep(seeds) : grid(seeds);

        LocalDateTime startedAt = LocalDateTime.now(clock);
        long start = clock.millis();
        int total = variants.stream().mapToInt(v -> v.specs().size()).sum();
        int[] index = {0};
        ScenarioRunner runner = new ScenarioRunner(line -> { });
        Map<Variant, List<RunResult>> results = new LinkedHashMap<>();
        for (Variant variant : variants) {
            List<RunResult> runs = new ArrayList<>();
            for (RunSpec spec : variant.specs()) {
                out.printf(Locale.ROOT, "run %d/%d  %s  %s  %s  seed %d%n", ++index[0], total, variant.label(),
                        spec.strategy().name(), spec.monitor().name(), spec.seed());
                runs.add(runner.runOne(spec));
            }
            results.put(variant, runs);
        }

        String writeError = null;
        List<Path> written = new ArrayList<>();
        for (Map.Entry<Variant, List<RunResult>> entry : results.entrySet()) {
            List<RunReport> reports = entry.getValue().stream().flatMap(r -> r.report().stream()).toList();
            if (reports.isEmpty() || writeError != null) {
                continue;
            }
            Path file = CsvExporter.fileFor(dir, startedAt, entry.getKey().label());
            try {
                CsvExporter.write(file, reports);
                written.add(file);
            } catch (IOException e) {
                writeError = "Cannot write to output directory '" + dir + "': " + e;
            }
        }

        out.println();
        out.print(experiment.equals("sweep") ? sweepTable(results) : gridTable(results));
        results.values().forEach(runs -> runs.forEach(r -> r.error().ifPresent(e -> out.printf(Locale.ROOT,
                "FAILED run: %s %s %s seed %d: %s%n", r.spec().scenario().name(), r.spec().strategy().name(),
                r.spec().monitor().name(), r.spec().seed(), e))));
        written.forEach(file -> out.println("Results written to " + file));
        out.printf(Locale.ROOT, "Wall-clock time: %.1f s%n", (clock.millis() - start) / 1000.0);
        if (writeError != null) {
            err.println(writeError);
            return 3;
        }
        return 0;
    }

    static List<Variant> sweep(List<Long> seeds) {
        List<Variant> variants = new ArrayList<>();
        for (double interval : INTERVALS) {
            SimulationParameters p = SimulationParameters.DEFAULTS.withProbeInterval(interval)
                    .withHeartbeatInterval(interval)
                    .withHeartbeatTimeout(HEARTBEAT_TIMEOUT_FACTOR * interval);
            List<RunSpec> specs = new ArrayList<>();
            for (MonitorType monitor : MonitorType.values()) {
                for (StrategyType strategy : StrategyType.values()) {
                    for (long seed : seeds) {
                        specs.add(RunSpec.of(ScenarioType.SERVER_FAILURE, strategy, monitor, seed, 1, p));
                    }
                }
            }
            variants.add(new Variant(String.format(Locale.ROOT, "SERVER_FAILURE_interval-%dms",
                    Math.round(interval * 1000)), specs));
        }
        return variants;
    }

    static List<Variant> grid(List<Long> seeds) {
        List<Variant> variants = new ArrayList<>();
        for (ScenarioType scenario : List.of(ScenarioType.SERVER_FAILURE, ScenarioType.BURST)) {
            for (boolean breaker : List.of(true, false)) {
                for (boolean retry : List.of(true, false)) {
                    List<RunSpec> specs = new ArrayList<>();
                    for (StrategyType strategy : StrategyType.values()) {
                        for (long seed : seeds) {
                            specs.add(new RunSpec(scenario, strategy, MonitorType.POLLING, seed, 1,
                                    SimulationParameters.DEFAULTS, breaker, retry));
                        }
                    }
                    variants.add(new Variant(scenario.name() + "_breaker-" + (breaker ? "on" : "off")
                            + "_retry-" + (retry ? "on" : "off"), specs));
                }
            }
        }
        return variants;
    }

    private static String sweepTable(Map<Variant, List<RunResult>> results) {
        StringBuilder text = new StringBuilder(String.format(Locale.ROOT, "%-11s %-9s %-23s %-21s%n",
                "Monitor", "Interval", "Detection ms", "Msgs per sim s"));
        for (Map.Entry<Variant, List<RunResult>> entry : results.entrySet()) {
            double interval = entry.getKey().specs().get(0).parameters().probeInterval();
            for (MonitorType monitor : MonitorType.values()) {
                List<RunReport> reports = reports(entry.getValue(), monitor);
                if (reports.isEmpty()) {
                    continue;
                }
                List<RunReport> detected = reports.stream().filter(r -> r.detectionMs().isPresent()).toList();
                text.append(String.format(Locale.ROOT, "%-11s %-9s %-23s %s%n", monitor.name(),
                        String.format(Locale.ROOT, "%.2f s", interval),
                        detected.isEmpty() ? "-" : stat(detected, r -> r.detectionMs().getAsDouble(), "%.3f"),
                        stat(reports, Experiments::messagesPerSecond, "%.2f")));
            }
        }
        return text.toString();
    }

    private static String gridTable(Map<Variant, List<RunResult>> results) {
        StringBuilder text = new StringBuilder(String.format(Locale.ROOT, "%-15s %-8s %-6s %-19s %-23s %s%n",
                "Scenario", "Breaker", "Retry", "Failed", "Failed before detect", "Availability %"));
        for (Map.Entry<Variant, List<RunResult>> entry : results.entrySet()) {
            RunSpec first = entry.getKey().specs().get(0);
            List<RunReport> reports = entry.getValue().stream().flatMap(r -> r.report().stream()).toList();
            if (reports.isEmpty()) {
                continue;
            }
            text.append(String.format(Locale.ROOT, "%-15s %-8s %-6s %-19s %-23s %s%n", first.scenario().name(),
                    first.circuitBreaker() ? "on" : "off", first.retry() ? "on" : "off",
                    stat(reports, r -> r.failed() + r.timedOut() + r.rejected(), "%.1f"),
                    stat(reports, RunReport::failedBeforeDetection, "%.1f"),
                    stat(reports, RunReport::availabilityPct, "%.3f")));
        }
        return text.toString();
    }

    private static List<RunReport> reports(List<RunResult> runs, MonitorType monitor) {
        return runs.stream().filter(r -> r.spec().monitor() == monitor).flatMap(r -> r.report().stream()).toList();
    }

    static double messagesPerSecond(RunReport r) {
        if (r.succeeded() == 0 || r.throughputRps() == 0) {
            return 0.0;
        }
        return r.monitoringMsgs() / (r.succeeded() / r.throughputRps());
    }

    private static String stat(List<RunReport> reports, ToDoubleFunction<RunReport> column, String number) {
        Summary.Stat s = Summary.Stat.of(reports, column);
        return String.format(Locale.ROOT, number + " +/- " + number, s.mean(), s.sd());
    }

    private static int seeds(String value) {
        try {
            int n = Integer.parseInt(value.trim());
            if (n >= 1 && n <= 1000) {
                return n;
            }
        } catch (NumberFormatException ignored) {
            // reported below
        }
        throw new IllegalArgumentException("Invalid value '" + value + "' for --seeds. Valid values: whole numbers "
                + "from 1 to 1000");
    }
}
