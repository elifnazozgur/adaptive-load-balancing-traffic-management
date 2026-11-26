package com.bil482.loadbalancer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * AT-06 (SRS NFR-U1, UI-4, UC-04 2a): an unknown strategy name on the command line is
 * rejected with a message that lists the five strategy names, exit code 2, and nothing is
 * run. PA2 checked the message through SwitchStrategyCommand only (command/AT06...); this
 * adds the exit code at the CLI boundary.
 */
class AT06InvalidStrategyExitCodeTest {

    private static final List<String> NAMES =
            List.of("ROUND_ROBIN", "WEIGHTED_ROUND_ROBIN", "LEAST_CONNECTIONS", "RANDOM", "ADAPTIVE");

    @Test
    void unknownStrategyListsTheFiveNamesAndExitsWithTwo() throws IOException {
        // The PA2 invalid names, in both option forms.
        for (String name : List.of("FASTEST", "ROUNDROBIN", "round robin", "", "   ")) {
            for (boolean joined : new boolean[]{false, true}) {
                Path out = Files.createTempDirectory("at06");
                String[] args = joined
                        ? new String[]{"--strategy=" + name, "--out", out.toString()}
                        : new String[]{"--strategy", name, "--out", out.toString()};
                CliAcceptanceSupport.Result r = CliAcceptanceSupport.run(args);
                String call = String.join(" ", args);

                assertEquals(App.INVALID_OPTION, r.code(), call);
                assertEquals(2, r.code(), call); // the literal SRS value, not only the constant
                assertTrue(r.err().contains("Unknown strategy '" + name + "'"), call + ": " + r.err());
                for (String valid : NAMES) {
                    assertTrue(r.err().contains(valid), call + ": " + valid + " missing in " + r.err());
                }
                assertEquals("", r.out(), call + ": nothing is run");
                try (Stream<Path> files = Files.list(out)) {
                    assertEquals(0L, files.count(), call + ": no CSV is written");
                }
            }
        }
    }
}