package com.bil482.loadbalancer;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** AT-13 / NFR-R1: fresh runs with the same configuration and seeds are byte-identical. */
class AT13ReproducibleCsvTest {
    @TempDir Path tmp;

    @Test
    void independentCliInvocationsReproduceEveryScenarioCsv() throws Exception {
        var first = ExperimentAcceptanceSupport.run(tmp.resolve("first"), "ALL", 2);
        var second = ExperimentAcceptanceSupport.run(tmp.resolve("second"), "ALL", 2);
        assertEquals(first.keySet(), second.keySet());
        for (String name : first.keySet()) assertArrayEquals(first.get(name), second.get(name), name);
    }
}
