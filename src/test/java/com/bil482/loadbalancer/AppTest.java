package com.bil482.loadbalancer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import org.junit.jupiter.api.Test;

class AppTest {

    @Test
    void printsACompleteSummaryThatIsStableUnderATurkishLocale() {
        String normal = output(Locale.US);
        String turkish = output(Locale.forLanguageTag("tr-TR"));

        assertEquals(normal, turkish);
        assertTrue(normal.contains("30.000 s: switch strategy ROUND_ROBIN -> ADAPTIVE [APPLIED]"));
        assertTrue(normal.contains("Completed: 1000 | succeeded: 1000 | failed: 0"));
        assertTrue(normal.contains("final strategy: ADAPTIVE"));
    }

    private static String output(Locale locale) {
        Locale previousLocale = Locale.getDefault();
        PrintStream previousOut = System.out;
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (PrintStream capture = new PrintStream(bytes, true, StandardCharsets.UTF_8)) {
            Locale.setDefault(locale);
            System.setOut(capture);
            App.main(new String[0]);
            return bytes.toString(StandardCharsets.UTF_8);
        } finally {
            System.setOut(previousOut);
            Locale.setDefault(previousLocale);
        }
    }
}
