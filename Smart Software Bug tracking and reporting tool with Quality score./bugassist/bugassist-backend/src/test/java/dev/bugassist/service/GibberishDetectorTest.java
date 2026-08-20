package dev.bugassist.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** Verifies the gibberish detector flags keyboard-mashing but not real reports. */
class GibberishDetectorTest {

    @Test
    void flagsKeyboardMashing() {
        assertTrue(GibberishDetector.looksGibberish(
                "dhfjdhgjdhjgdg fkjfjdhjhgfhjffhjfhgjf kdjcnmkcdmd", 0.4));
    }

    @Test
    void acceptsRealReportText() {
        assertFalse(GibberishDetector.looksGibberish(
                "Checkout fails with a server error when paying by card and no order is created", 0.4));
    }

    @Test
    void doesNotFlagShortOrNumericInput() {
        // too few scoreable words to judge -> must not block
        assertFalse(GibberishDetector.looksGibberish("1. 2. 3.", 0.4));
        assertFalse(GibberishDetector.looksGibberish("ok yes no", 0.4));
    }

    @Test
    void coherenceIsLowForGibberishHighForProse() {
        assertTrue(GibberishDetector.coherence("dhfjdhgj kdjcnmkcdmd fkjfjdhj") < 0.3);
        assertTrue(GibberishDetector.coherence("the payment page shows an error every time") > 0.8);
    }
}
