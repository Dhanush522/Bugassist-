package dev.bugassist.service;

import dev.bugassist.domain.Bug;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

// Tests for QualityScoreService - GENERAL scores the essentials, TECHNICAL scores the
// full checklist, both normalised to 0-100. Expected values worked out by hand from the weights.
class QualityScoringRulesetTest {

    private final QualityScoreService svc = new QualityScoreService();

    private static final String GOOD_DESC = "The save button does not respond when it is clicked";
    private static final String GOOD_TITLE = "Save button unresponsive";

    private static Bug base(String mode) {
        Bug b = new Bug();
        b.setReportMode(mode);
        return b;
    }

    // ---- main behaviours -------------------------------------------------

    @Test
    @DisplayName("A concise GENERAL report scores well and is judged under GENERAL rules")
    void generalConciseReportScoresWell() {
        Bug b = base("GENERAL");
        b.setTitle(GOOD_TITLE);
        b.setDescription(GOOD_DESC);
        b.setCategory("UI");
        b.setLogs("user note: happens every time");   // counts as evidence
        var r = svc.evaluate(b);
        assertEquals(QualityScoreService.GENERAL, r.ruleset());
        assertEquals(100, r.score(), "all four GENERAL rules pass");
        assertTrue(r.score() >= 85 && "Excellent".equals(r.grade()));
    }

    @Test
    @DisplayName("A complete TECHNICAL report is scored on the full checklist")
    void technicalFullReportScoredOnFullChecklist() {
        Bug b = base("TECHNICAL");
        b.setTitle(GOOD_TITLE);
        b.setDescription(GOOD_DESC);
        b.setSteps("1. open app\n2. click save");
        b.setExpected("The record is saved");
        b.setActual("Nothing happens");
        b.setCategory("UI");
        b.setLogs("NullPointerException at SaveController.save line 42");
        var r = svc.evaluate(b);
        assertEquals(QualityScoreService.TECHNICAL, r.ruleset());
        assertEquals(8, r.passed().size(), "all eight technical rules pass");
        assertEquals(100, r.score());
    }

    @Test
    @DisplayName("Null reportMode defaults to the TECHNICAL ruleset")
    void nullReportModeDefaultsToTechnical() {
        Bug b = base(null);
        b.setTitle(GOOD_TITLE);
        b.setDescription(GOOD_DESC);
        assertEquals(QualityScoreService.TECHNICAL, svc.classify(b));
        assertEquals(QualityScoreService.TECHNICAL, svc.evaluate(b).ruleset());
    }

    // ---- exact-score, field-presence combinations ----------------------------

    static Stream<Arguments> scoredReports() {
        return Stream.of(
            // GENERAL: title25 + desc35 + category20 + evidence20
            Arguments.of(general(true, true, true, true), "GENERAL", 100),
            Arguments.of(general(true, true, false, false), "GENERAL", 60),  // title+desc
            Arguments.of(general(true, false, false, false), "GENERAL", 25), // title only
            Arguments.of(general(false, false, false, false), "GENERAL", 0), // nothing
            Arguments.of(general(true, true, true, false), "GENERAL", 80),   // no evidence
            // TECHNICAL: title12 desc14 steps12 expected12 actual12 context12 evidence12 diag14
            Arguments.of(technicalFull(), "TECHNICAL", 100),
            Arguments.of(technicalSparse(), "TECHNICAL", 38),   // title+desc+category(context)
            Arguments.of(technicalShortLogs(), "TECHNICAL", 50) // above + evidence (logs<12)
        );
    }

    private static Bug general(boolean title, boolean desc, boolean category, boolean evidence) {
        Bug b = base("GENERAL");
        if (title) b.setTitle(GOOD_TITLE);
        if (desc) b.setDescription(GOOD_DESC);
        if (category) b.setCategory("UI");
        if (evidence) b.setLogs("note");
        return b;
    }

    private static Bug technicalFull() {
        Bug b = base("TECHNICAL");
        b.setTitle(GOOD_TITLE);
        b.setDescription(GOOD_DESC);
        b.setSteps("1. click save");
        b.setExpected("saved");
        b.setActual("nothing");
        b.setCategory("UI");
        b.setLogs("NullPointerException stack trace here");
        return b;
    }

    private static Bug technicalSparse() {
        Bug b = base("TECHNICAL");
        b.setTitle(GOOD_TITLE);
        b.setDescription(GOOD_DESC);
        b.setCategory("UI"); // context
        return b;
    }

    private static Bug technicalShortLogs() {
        Bug b = technicalSparse();
        b.setLogs("error"); // evidence (>=1) but not diagnostics (<12)
        return b;
    }

    @ParameterizedTest(name = "{1} report scores {2}")
    @DisplayName("Field-presence combinations produce the exact normalised score")
    @MethodSource("scoredReports")
    void exactScores(Bug bug, String expectedRuleset, int expectedScore) {
        var r = svc.evaluate(bug);
        assertEquals(expectedRuleset, r.ruleset());
        assertEquals(expectedScore, r.score());
        assertEquals(100, r.max(), "both rulesets normalise to a max of 100");
        assertTrue(r.score() >= 0 && r.score() <= 100, "score within 0..100");
        assertTrue(r.earned() <= r.max());
    }

    // ---- same report: GENERAL never scores below TECHNICAL -------------------

    static Stream<Bug> sparseReports() {
        return Stream.of(
            sparse(true, true, true, false, false, false),   // title+desc+category
            sparse(true, true, false, false, false, false),  // title+desc
            sparse(true, false, false, false, false, false), // title only
            sparse(false, false, false, false, false, false),// empty
            sparse(true, true, true, true, false, false),    // + steps
            sparse(true, true, true, true, true, true)       // + steps+expected+actual
        );
    }

    private static Bug sparse(boolean title, boolean desc, boolean category,
                              boolean steps, boolean expected, boolean actual) {
        Bug b = new Bug();
        if (title) b.setTitle(GOOD_TITLE);
        if (desc) b.setDescription(GOOD_DESC);
        if (category) b.setCategory("UI");
        if (steps) b.setSteps("1. do a thing");
        if (expected) b.setExpected("works");
        if (actual) b.setActual("broken");
        return b;
    }

    @ParameterizedTest
    @DisplayName("The same sparse report never scores lower under GENERAL than TECHNICAL")
    @MethodSource("sparseReports")
    void generalNeverBelowTechnical(Bug bug) {
        bug.setReportMode("GENERAL");
        int g = svc.score(bug);
        bug.setReportMode("TECHNICAL");
        int t = svc.score(bug);
        assertTrue(g >= t, "GENERAL(" + g + ") >= TECHNICAL(" + t + ")");
        assertTrue(g >= 0 && g <= 100 && t >= 0 && t <= 100, "both within 0..100");
    }
}
