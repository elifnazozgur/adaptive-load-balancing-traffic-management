package com.bil482.loadbalancer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bil482.loadbalancer.balancer.strategy.StrategyType;
import com.bil482.loadbalancer.experiment.MonitorType;
import com.bil482.loadbalancer.experiment.ScenarioType;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * AT-20 (SRS NFR-U2, UI-1): following the README, the one command after the build runs an
 * experiment and prints the summary, and {@code --help} lists every option.
 *
 * <p>Design decisions:
 * <ul>
 *   <li>The command is read from README.md, not copied into the test, so the test fails
 *       when the README and the CLI drift apart. It is the first {@code java -jar} line that
 *       follows {@code mvn clean verify} in the same code block.</li>
 *   <li>{@code --out} is added when the README command has none, so the test does not write
 *       into the repository's results directory; the output location is not part of AT-20.</li>
 * </ul>
 */
class AT20ReadmeCommandTest {

    private static final String JAR = "java -jar target/adaptive-load-balancer.jar";
    private static final List<String> OPTIONS =
            List.of("--scenario", "--strategy", "--requests", "--seeds", "--monitor", "--out", "--help");

    @Test
    void theReadmeCommandAfterTheBuildRunsAnExperimentAndPrintsTheSummary() throws IOException {
        List<String> args = new ArrayList<>(readmeCommand());
        Path out = Files.createTempDirectory("at20");
        if (!args.contains("--out")) {
            args.add("--out");
            args.add(out.toString());
        }
        CliAcceptanceSupport.Result r = CliAcceptanceSupport.run(args.toArray(String[]::new));

        assertEquals(App.OK, r.code(), r.err());
        assertEquals("", r.err());
        assertTrue(r.out().contains("Scenario") && r.out().contains("Avg ms") && r.out().contains("Fairness"),
                "summary table header missing:\n" + r.out());
        assertTrue(r.out().contains("Results written to "), r.out());
        assertFalse(r.out().contains("FAILED run:"), r.out());
    }

    @Test
    void helpListsEveryOptionAndItsValues() {
        CliAcceptanceSupport.Result r = CliAcceptanceSupport.run("--help");
        assertEquals(App.OK, r.code());
        List<String> expected = new ArrayList<>(OPTIONS);
        Arrays.stream(ScenarioType.values()).map(Enum::name).forEach(expected::add);
        Arrays.stream(StrategyType.values()).map(Enum::name).forEach(expected::add);
        Arrays.stream(MonitorType.values()).map(Enum::name).forEach(expected::add);
        for (String text : expected) {
            assertTrue(r.out().contains(text), text + " missing in --help:\n" + r.out());
        }
    }

    /** The arguments of the first {@code java -jar} line after {@code mvn clean verify}. */
    private static List<String> readmeCommand() throws IOException {
        List<String> lines = Files.readAllLines(Path.of("README.md"), StandardCharsets.UTF_8);
        boolean built = false;
        for (String line : lines) {
            String text = line.trim();
            if (text.startsWith("```")) {
                built = false; // the build and the run must be in the same code block
            } else if (text.equals("mvn clean verify")) {
                built = true;
            } else if (built && text.startsWith(JAR)) {
                String rest = text.substring(JAR.length()).trim();
                return rest.isEmpty() ? List.of() : List.of(rest.split("\\s+"));
            }
        }
        throw new AssertionError("README.md has no '" + JAR + "' line after 'mvn clean verify'");
    }
}