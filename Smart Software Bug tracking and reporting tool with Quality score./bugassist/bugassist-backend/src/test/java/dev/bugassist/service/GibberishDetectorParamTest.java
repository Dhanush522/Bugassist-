package dev.bugassist.service;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.*;

// Parameterised tests for GibberishDetector.looksGibberish, using a 0.4 threshold
// (at least 40% of the words need to be readable for the text to pass).
class GibberishDetectorParamTest {

    private static final double THRESHOLD = 0.4;

    @ParameterizedTest(name = "real report text is NOT gibberish: \"{0}\"")
    @ValueSource(strings = {
            "Checkout fails with a server error when paying by card",
            "The login page rejects my correct password every time",
            "Search returns no results for valid queries on the storefront",
            "Users cannot upload images larger than four megabytes",
            "The dashboard times out when loading a large date range",
            "Payment gateway returns a server error on every transaction",
            "Please describe the steps to reproduce this problem clearly"
    })
    @DisplayName("Genuine English report text is accepted (not gibberish)")
    void realEnglishIsNotGibberish(String text) {
        assertFalse(GibberishDetector.looksGibberish(text, THRESHOLD),
                "should NOT be flagged as gibberish: " + text);
    }

    @ParameterizedTest(name = "keyboard-mash IS gibberish: \"{0}\"")
    @ValueSource(strings = {
            "dhfjdhgjdhjgdg fkjfjdhjhgfhjffhjfhgjf kdjcnmkcdmd", // no-vowel mashing
            "bcdfg hjklm npqrs",                                  // no vowels
            "zxcvbnm lkjhgf qwrtp",                               // keyboard rows, no vowels
            "xxxxx yyyyy zzzzz",                                  // repeated chars, no vowels
            "brrrr grrrr hmmmm",                                  // repeated consonants
            "hjkl bcdf mnpq",                                     // short no-vowel noise
            "kdjcnmk dhfjdhg fkjfjdh",                            // random mash
            "ppppp qqqqq wwwww",                                  // repeated chars
            "aeiou bcdfg hjklm"                                   // all-vowel + no-vowel, both unreadable
    })
    @DisplayName("Keyboard-mash / no-vowel / repeated-char noise is flagged as gibberish")
    void noiseIsGibberish(String text) {
        assertTrue(GibberishDetector.looksGibberish(text, THRESHOLD),
                "should be flagged as gibberish: " + text);
    }

    @ParameterizedTest(name = "too few scoreable words -> NOT flagged: \"{0}\"")
    @ValueSource(strings = {
            "1. 2. 3.",   // numeric only, nothing to judge
            "ok no hi",   // all shorter than 3 letters
            "yes no"      // fewer than three scoreable words
    })
    @DisplayName("Input with fewer than three scoreable words is never flagged")
    void insufficientWordsNotFlagged(String text) {
        assertFalse(GibberishDetector.looksGibberish(text, THRESHOLD),
                "conservative detector must not flag: " + text);
    }
}
