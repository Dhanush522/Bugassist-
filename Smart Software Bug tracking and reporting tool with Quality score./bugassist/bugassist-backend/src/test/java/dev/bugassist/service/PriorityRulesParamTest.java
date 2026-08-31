package dev.bugassist.service;

import dev.bugassist.domain.Bug;
import dev.bugassist.domain.Frequency;
import dev.bugassist.domain.Priority;
import dev.bugassist.domain.Severity;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

// Tests for PriorityClassificationService - severity/frequency/category/keyword points
// add up to a LOW/MEDIUM/HIGH/CRITICAL band. Numbers were worked out by hand from the weights.
class PriorityRulesParamTest {

    private final PriorityClassificationService svc = new PriorityClassificationService();

    // plain wording, no impact keywords in it
    private static Bug neutral(Severity sev, Frequency freq, String category) {
        Bug b = new Bug();
        b.setTitle("Layout spacing tweak");
        b.setDescription("The spacing between menu items looks a little off");
        b.setSeverity(sev);
        b.setFrequency(freq);
        b.setCategory(category);
        return b;
    }

    @ParameterizedTest(name = "sev={0}, freq={1} -> {2}")
    @DisplayName("Severity x Frequency matrix maps to the expected priority band")
    @CsvSource({
        // severity, frequency, expected band  (points = sevPts + freqPts)
        "BLOCKER, ALWAYS,    CRITICAL",  // 40+22=62
        "BLOCKER, OFTEN,     HIGH",      // 40+15=55
        "BLOCKER, SOMETIMES, HIGH",      // 40+8 =48
        "BLOCKER, RARELY,    HIGH",      // 40+3 =43
        "MAJOR,   ALWAYS,    HIGH",      // 26+22=48
        "MAJOR,   OFTEN,     MEDIUM",    // 26+15=41
        "MAJOR,   SOMETIMES, MEDIUM",    // 26+8 =34
        "MAJOR,   RARELY,    MEDIUM",    // 26+3 =29
        "MINOR,   ALWAYS,    MEDIUM",    // 12+22=34
        "MINOR,   OFTEN,     MEDIUM",    // 12+15=27
        "MINOR,   SOMETIMES, LOW",       // 12+8 =20
        "MINOR,   RARELY,    LOW",       // 12+3 =15
        "TRIVIAL, ALWAYS,    MEDIUM",    // 4+22 =26
        "TRIVIAL, OFTEN,     LOW",       // 4+15 =19
        "TRIVIAL, SOMETIMES, LOW",       // 4+8  =12
        "TRIVIAL, RARELY,    LOW"        // 4+3  =7
    })
    void severityFrequencyMatrix(Severity sev, Frequency freq, Priority expected) {
        var r = svc.classify(neutral(sev, freq, null));
        assertEquals(expected, r.level(), "band for " + sev + "/" + freq);
        assertFalse(r.reasons().isEmpty(), "severity + frequency should yield reasons");
        assertTrue(r.points() > 0, "points should be positive when signals present");
    }

    static Stream<Arguments> signalCases() {
        return Stream.of(
            // sensitive category (+18) and/or impact keyword (+14) on top of base points
            Arguments.of(neutralKw("MINOR", "RARELY", "Security", false), Priority.MEDIUM, 33), // 12+3+18
            Arguments.of(neutralKw("MAJOR", "SOMETIMES", "Payments", false), Priority.HIGH, 52), // 26+8+18
            Arguments.of(neutralKw("TRIVIAL", "RARELY", null, true), Priority.LOW, 21),          // 4+3+14
            Arguments.of(neutralKw("BLOCKER", "ALWAYS", "Database", true), Priority.CRITICAL, 94), // 40+22+18+14
            Arguments.of(neutralKw("MINOR", "SOMETIMES", "UI", false), Priority.LOW, 20)          // 12+8 (UI not sensitive)
        );
    }

    private static Bug neutralKw(String sev, String freq, String category, boolean impact) {
        Bug b = neutral(Severity.valueOf(sev), Frequency.valueOf(freq), category);
        if (impact) b.setDescription("The service will crash and users see a 500 error");
        return b;
    }

    @ParameterizedTest(name = "{1} @ {2}pts")
    @DisplayName("Category sensitivity and impact keywords add their documented points")
    @MethodSource("signalCases")
    void categoryAndKeywordSignals(Bug bug, Priority expectedLevel, int expectedPoints) {
        var r = svc.classify(bug);
        assertEquals(expectedPoints, r.points(), "computed points");
        assertEquals(expectedLevel, r.level(), "priority band");
    }

    @ParameterizedTest(name = "keyword \"{0}\" fires impact rule")
    @DisplayName("Each high-impact keyword is detected in free text")
    @CsvSource({ "crash", "data loss", "cannot login", "outage", "breach", "corrupt" })
    void impactKeywordsDetected(String keyword) {
        Bug b = new Bug();
        b.setTitle("Observed problem");
        b.setDescription("We noticed a " + keyword + " during checkout");
        // no severity/frequency/category -> only the +14 keyword rule can fire
        var r = svc.classify(b);
        assertEquals(14, r.points(), "only the keyword rule should contribute");
        assertTrue(r.reasons().stream().anyMatch(s -> s.contains("keyword")),
                "a keyword reason should be present");
    }

    @org.junit.jupiter.api.Test
    @DisplayName("An empty bug yields LOW priority with zero points and no reasons")
    void emptyBugIsLowWithNoReasons() {
        var r = svc.classify(new Bug());
        assertEquals(Priority.LOW, r.level());
        assertEquals(0, r.points());
        assertTrue(r.reasons().isEmpty());
    }

    @org.junit.jupiter.api.Test
    @DisplayName("Deinflation flags an over-claimed severity against weak grounded signals")
    void deinflationFlagsOverClaim() {
        Bug b = neutral(Severity.BLOCKER, Frequency.RARELY, null); // reporter says BLOCKER
        var d = svc.deinflation(b);
        assertEquals(Priority.CRITICAL, d.reporterImplied());
        assertEquals(Priority.LOW, d.groundedPriority()); // only freq RARELY (+3) -> LOW
        assertTrue(d.inflated(), "CRITICAL vs LOW is a >=2 rank gap");
    }

    @org.junit.jupiter.api.Test
    @DisplayName("Deinflation accepts a severity consistent with grounded signals")
    void deinflationAcceptsConsistentSeverity() {
        Bug b = neutralKw("MAJOR", "ALWAYS", "Security", false); // grounded 22+18=40 -> CRITICAL
        var d = svc.deinflation(b);
        assertFalse(d.inflated(), "MAJOR(implies HIGH) is not >=2 ranks above grounded");
    }
}
