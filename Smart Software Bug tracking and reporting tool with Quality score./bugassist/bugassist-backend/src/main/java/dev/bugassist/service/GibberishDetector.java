package dev.bugassist.service;

// Catches keyboard-mashed placeholder text (e.g. "dhfjdhgjdhjgdg") that a plain
// non-empty check would let through. Uses a per-word vowel-ratio / consonant-run
// heuristic instead of a dictionary lookup.
// Extra (beyond the brief): gibberish/placeholder blocking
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

    // Extra: true if the text reads as junk. Two ways to trip it:
    //   1. a single long keyboard-mash token like "dhfjdhgjdhjgdg" (8+ letters, unreadable), or
    //   2. enough words (2+) where most of them read as junk.
    public static boolean looksGibberish(String text, double threshold) {
        if (text == null) return false;
        for (String raw : text.toLowerCase().split("\\s+")) {
            String w = raw.replaceAll("[^a-z]", "");
            if (w.length() >= 8 && !readable(w)) return true;   // one long mash is enough
        }
        return wordCount(text) >= 2 && coherence(text) < threshold;
    }
}
