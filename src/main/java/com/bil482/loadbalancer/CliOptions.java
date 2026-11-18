package com.bil482.loadbalancer;

import com.bil482.loadbalancer.balancer.strategy.StrategyType;
import com.bil482.loadbalancer.experiment.ExperimentConfig;
import com.bil482.loadbalancer.experiment.MonitorType;
import com.bil482.loadbalancer.experiment.ScenarioType;
import com.bil482.loadbalancer.experiment.SimulationParameters;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * The command-line options of SRS UI-1, UI-2 and UC-04 step 2, parsed and validated.
 *
 * <p>Design decisions (team decision, 17 Nov 2026):
 * <ul>
 *   <li>The options are parsed by hand; no command-line library is added (SRS §7.2, AT-21).
 *       {@code --name value} and {@code --name=value} are both accepted.</li>
 *   <li>Names are case-insensitive, as for {@code StrategyType.fromName}; {@code ALL}
 *       selects every value.</li>
 *   <li>Defaults: {@code --scenario EQUAL}, {@code --strategy ALL}, {@code --requests 100000},
 *       {@code --seeds 5} (SRS §5.5.1), {@code --monitor POLLING}, {@code --out results}.
 *       {@code --seeds n} runs the seeds 42, 43, ..., 42 + n - 1.</li>
 * </ul>
 *
 * @param scenarios  selected scenarios in declaration order
 * @param strategies selected strategies in declaration order
 * @param monitors   selected monitors in declaration order
 * @param requests   requests per run
 * @param seedCount  number of seeds per configuration
 * @param out        output directory for the CSV files
 * @param help       whether {@code --help} was given; nothing is run then
 */
record CliOptions(List<ScenarioType> scenarios, List<StrategyType> strategies, List<MonitorType> monitors,
                  long requests, int seedCount, Path out, boolean help) {

    /** First seed; the console example of SRS §7.1 starts with seed 42. */
    static final long FIRST_SEED = 42;

    static final long DEFAULT_REQUESTS = 100_000;

    /** Upper limit of {@code --seeds}, a guard against typing mistakes. */
    static final int MAX_SEEDS = 1_000;

    private static final List<String> OPTIONS =
            List.of("--scenario", "--strategy", "--requests", "--seeds", "--monitor", "--out", "--help");

    /**
     * Parses the arguments.
     *
     * @throws IllegalArgumentException with a message that names the invalid value and lists
     *                                  the valid values (NFR-U1, UI-4)
     */
    static CliOptions parse(String[] args) {
        Objects.requireNonNull(args, "args");
        Map<String, String> values = new LinkedHashMap<>();
        boolean help = false;
        for (int i = 0; i < args.length; i++) {
            String arg = Objects.requireNonNull(args[i], "argument");
            String name = arg;
            String value = null;
            int equals = arg.indexOf('=');
            if (arg.startsWith("--") && equals > 0) {
                name = arg.substring(0, equals);
                value = arg.substring(equals + 1);
            }
            name = name.toLowerCase(Locale.ROOT);
            if (!OPTIONS.contains(name)) {
                throw new IllegalArgumentException("Unknown option '" + arg + "'. Valid options: "
                        + String.join(", ", OPTIONS));
            }
            if (name.equals("--help")) {
                help = true;
                continue;
            }
            if (value == null) {
                if (i + 1 >= args.length || args[i + 1].startsWith("--")) {
                    throw new IllegalArgumentException("Missing value for " + name + ". " + allowed(name));
                }
                value = args[++i];
            }
            if (values.put(name, value) != null) {
                throw new IllegalArgumentException("Option " + name + " is given more than once.");
            }
        }
        return new CliOptions(
                choose(values.getOrDefault("--scenario", "EQUAL"), ScenarioType.values(), "scenario",
                        ScenarioType::fromName),
                choose(values.getOrDefault("--strategy", "ALL"), StrategyType.values(), "strategy",
                        StrategyType::fromName),
                choose(values.getOrDefault("--monitor", "POLLING"), MonitorType.values(), "monitor",
                        CliOptions::monitor),
                number(values.getOrDefault("--requests", String.valueOf(DEFAULT_REQUESTS)), "--requests",
                        1, ExperimentConfig.MAX_REQUESTS),
                (int) number(values.getOrDefault("--seeds",
                        String.valueOf(SimulationParameters.DEFAULTS.seedsPerConfiguration())), "--seeds", 1, MAX_SEEDS),
                Path.of(values.getOrDefault("--out", "results")),
                help);
    }

    /** Builds the experiment configuration (UC-04 step 2). */
    ExperimentConfig toConfig() {
        List<Long> seeds = new ArrayList<>(seedCount);
        for (int i = 0; i < seedCount; i++) {
            seeds.add(FIRST_SEED + i);
        }
        return new ExperimentConfig(scenarios, strategies, monitors, seeds, requests, SimulationParameters.DEFAULTS);
    }

    /** The text of {@code --help}: every option with its allowed values and default (UI-1). */
    static String helpText() {
        return String.join(System.lineSeparator(),
                "Usage: java -jar adaptive-load-balancer.jar [options]",
                "",
                "Runs every scenario x strategy x monitor x seed and writes one CSV row per run to",
                "<out>/<timestamp>_<scenario>.csv, then prints a summary table.",
                "",
                "Options:",
                "  --scenario NAME   " + names(ScenarioType.values()) + " or ALL (default: EQUAL)",
                "  --strategy NAME   " + names(StrategyType.values()) + " or ALL (default: ALL)",
                "  --requests N      requests per run, 1 to " + ExperimentConfig.MAX_REQUESTS
                        + " (default: " + DEFAULT_REQUESTS + ");",
                "                    SERVER_FAILURE and BURST always run 100 s of simulated time",
                "  --seeds N         seeds per configuration, 1 to " + MAX_SEEDS
                        + " (default: 5); seeds 42, 43, ...",
                "  --monitor NAME    " + names(MonitorType.values()) + " or ALL (default: POLLING)",
                "  --out DIR         output directory for the CSV files (default: results)",
                "  --help            prints this text",
                "",
                "Exit codes: 0 success, 2 invalid option, 3 output directory not writable.");
    }

    private static <E extends Enum<E>> List<E> choose(String value, E[] all, String what,
                                                      Function<String, E> byName) {
        if (value.trim().equalsIgnoreCase("ALL")) {
            return List.of(all);
        }
        try {
            return List.of(byName.apply(value));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Unknown " + what + " '" + value + "'. Valid values: "
                    + names(all) + ", ALL");
        }
    }

    private static MonitorType monitor(String name) {
        String key = name.trim().toUpperCase(Locale.ROOT);
        for (MonitorType type : MonitorType.values()) {
            if (type.name().equals(key)) {
                return type;
            }
        }
        throw new IllegalArgumentException(name);
    }

    private static long number(String value, String option, long min, long max) {
        long parsed;
        try {
            parsed = Long.parseLong(value.trim());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Invalid value '" + value + "' for " + option
                    + ". Valid values: whole numbers from " + min + " to " + max);
        }
        if (parsed < min || parsed > max) {
            throw new IllegalArgumentException("Invalid value '" + value + "' for " + option
                    + ". Valid values: whole numbers from " + min + " to " + max);
        }
        return parsed;
    }

    private static String allowed(String option) {
        return switch (option) {
            case "--scenario" -> "Valid values: " + names(ScenarioType.values()) + ", ALL";
            case "--strategy" -> "Valid values: " + names(StrategyType.values()) + ", ALL";
            case "--monitor" -> "Valid values: " + names(MonitorType.values()) + ", ALL";
            case "--requests" -> "Valid values: whole numbers from 1 to " + ExperimentConfig.MAX_REQUESTS;
            case "--seeds" -> "Valid values: whole numbers from 1 to " + MAX_SEEDS;
            default -> "Valid values: a directory path";
        };
    }

    private static String names(Enum<?>[] values) {
        return Arrays.stream(values).map(Enum::name).collect(Collectors.joining(", "));
    }
}
