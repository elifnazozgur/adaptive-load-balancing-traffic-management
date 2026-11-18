package com.bil482.loadbalancer;

import com.bil482.loadbalancer.experiment.ExperimentConfig;
import com.bil482.loadbalancer.experiment.RunResult;
import com.bil482.loadbalancer.experiment.ScenarioRunner;
import com.bil482.loadbalancer.experiment.ScenarioType;
import com.bil482.loadbalancer.experiment.Summary;
import com.bil482.loadbalancer.metrics.CsvExporter;
import com.bil482.loadbalancer.metrics.RunReport;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Command-line entry point (SRS UC-04, UI-1–UI-5, NFR-U1, NFR-U2; Architecture C1). It
 * replaces the PA2 demo main (SDD §17.1).
 *
 * <p>Exit codes (UC-04 2a, 6a): 0 success, 2 invalid option (nothing is run), 3 output
 * directory not writable (the summary is still printed). Wall-clock time appears only on
 * the console, never in the CSV (UC-04 step 6). A run that fails inside the simulation is
 * listed under the summary and does not change the exit code (NFR-R3).
 */
public final class App {

    static final int OK = 0;
    static final int INVALID_OPTION = 2;
    static final int OUTPUT_NOT_WRITABLE = 3;

    private App() { }

    public static void main(String[] args) {
        System.exit(run(args, System.out, System.err, Clock.systemDefaultZone()));
    }

    /**
     * Runs the command line and returns the exit code.
     *
     * @param clock wall clock, used only for the CSV file name and the console run time
     */
    static int run(String[] args, PrintStream out, PrintStream err, Clock clock) {
        CliOptions options;
        try {
            options = CliOptions.parse(args);
        } catch (IllegalArgumentException invalid) {
            err.println(invalid.getMessage()); // UC-04 2a, UI-4
            return INVALID_OPTION;
        }
        if (options.help()) {
            out.println(CliOptions.helpText()); // UI-1
            return OK;
        }
        ExperimentConfig config = options.toConfig();
        if (config.scenarios().stream().anyMatch(s -> s.scenario().hasFixedDuration())) {
            out.println("Note: SERVER_FAILURE and BURST run for 100 s of simulated time; "
                    + "--requests is ignored for them.");
        }

        LocalDateTime startedAt = LocalDateTime.now(clock);
        long start = clock.millis();
        boolean showMonitor = config.monitors().size() > 1;
        List<RunResult> results = new ScenarioRunner(out::println).run(config); // UC-04 steps 3–5

        // UC-04 step 6: one CSV file per scenario, one row per completed run.
        List<Path> written = new ArrayList<>();
        String writeError = null;
        for (ScenarioType scenario : config.scenarios()) {
            List<RunReport> reports = results.stream().filter(r -> r.spec().scenario() == scenario)
                    .flatMap(r -> r.report().stream()).toList();
            if (reports.isEmpty() || writeError != null) {
                continue;
            }
            Path file = CsvExporter.fileFor(options.out(), startedAt, scenario.name());
            try {
                CsvExporter.write(file, reports);
                written.add(file);
            } catch (IOException e) {
                writeError = "Cannot write to output directory '" + options.out() + "': " + e;
            }
        }

        out.println();
        out.print(Summary.format(results, showMonitor)); // UC-04 step 7, UI-3
        written.forEach(file -> out.println("Results written to " + file));
        out.printf(Locale.ROOT, "Wall-clock time: %.1f s%n", (clock.millis() - start) / 1000.0);
        if (writeError != null) {
            err.println(writeError); // UC-04 6a
            return OUTPUT_NOT_WRITABLE;
        }
        return OK;
    }
}
