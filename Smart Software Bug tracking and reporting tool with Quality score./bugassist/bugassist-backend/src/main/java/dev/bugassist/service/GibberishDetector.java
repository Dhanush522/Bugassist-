package dev.bugassist.service;

/**
 * Detects placeholder / keyboard-mashed ("gibberish") text so the system can
 * reject reports a developer could never act on — e.g. "dhfjdhgjdhjgdg". A plain
 * completeness score is blind to this (the field is non-empty, so it passes),
 * which is exactly the gap hr200's report lists as unfinished future work.
 *
 * <p>Method: a character-level readability heuristic (no dictionary needed).
 * A word is "readable" only if it has a plausible vowel ratio and no long
 * consonant run; the text's <em>coherence</em> is the fraction of readable
 * words. Deterministic and explainable.</p>
 */
public final class GibberishDetector {

    private GibberishDetector() { }

    private static final String VOWELS = "aeiou";

    /** Number of scoreable words (alphabetic, length &ge; 3). */
    public static int wordCount(String text) {
        if (text == null) return 0;
        int n = 0;
        for (String raw : text.toLowerCase().split("\\s+")) {
            if (raw.replaceAll("[^a-z]", "").length() >= 3) n++;
        }
        return n;
    }

    /** Fraction of readable words (0..1). Returns 1 when there's nothing to judge. */
    public static double coherence(String text) {
        if (text == null) return 1.0;
        int words = 0, good = 0;
        for (String raw : text.toLowerCase().split("\\s+")) {
            String w = raw.replaceAll("[^a-z]", "");
            if (w.length() < 3) continue;         // skip numbers / short tokens like "1." or "ok"
            words++;
            if (readable(w)) good++;
        }
        return words == 0 ? 1.0 : good / (double) words;
    }

    private static boolean readable(String w) {
        int vowels = 0, run = 0, maxRun = 0;
        for (char c : w.toCharArray()) {
            if (VOWELS.indexOf(c) >= 0) { vowels++; run = 0; }
            else { run++; maxRun = Math.max(maxRun, run); }
        }
        if (vowels == 0) return false;                 // no vowel at all -> mashing
        if (maxRun > 4) return false;                  // long consonant cluster
        double vr = vowels / (double) w.length();
        return vr >= 0.15 && vr <= 0.85;               // implausible vowel ratio -> gibberish
    }

    /**
     * True when the text has enough words to judge AND most of them are
     * unreadable. Conservative (needs &ge; 3 words) to avoid false positives.
     */
    public static boolean looksGibberish(String text, double threshold) {
        return wordCount(text) >= 3 && coherence(text) < threshold;
    }
}
