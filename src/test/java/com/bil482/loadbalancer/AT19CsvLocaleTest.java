package com.bil482.loadbalancer;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Path;
import java.util.Locale;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** AT-19 / NFR-PO1: Turkish and US locale cannot change CSV bytes or enum resolution. */
class AT19CsvLocaleTest {
    @TempDir Path tmp;

    @Test
    void allScenariosAreIdenticalUnderTurkishAndEnglishLocales() throws Exception {
        Locale original = Locale.getDefault();
        try {
            Locale.setDefault(Locale.US);
            var us = ExperimentAcceptanceSupport.run(tmp.resolve("us"), "all", 1);
            Locale.setDefault(Locale.forLanguageTag("tr-TR"));
            var tr = ExperimentAcceptanceSupport.run(tmp.resolve("tr"), "all", 1);
            assertEquals(us.keySet(), tr.keySet());
            for (String name : us.keySet()) assertArrayEquals(us.get(name), tr.get(name), name);
        } finally {
            Locale.setDefault(original);
        }
    }
}
