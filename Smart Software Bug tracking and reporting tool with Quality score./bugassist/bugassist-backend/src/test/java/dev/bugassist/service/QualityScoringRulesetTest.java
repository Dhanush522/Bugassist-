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
        b.setLogs("user note: happens every time");   // counts as evidence
        var r = svc.evaluate(b);
        assertEquals(QualityScoreService.GENERAL, r.ruleset());
        assertEquals(100, r.score(), "all three GENERAL rules pass (title + description + evidence)");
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
            // GENERAL: title30 + desc40 + evidence30 (no technical category - a general user
            // shouldn't have to know Backend vs Frontend)
            Arguments.of(general(true, true, true), "GENERAL", 100),
            Arguments.of(general(true, true, false), "GENERAL", 70),  // title+desc, no evidence
            Arguments.of(general(true, false, false), "GENERAL", 30), // title only
            Arguments.of(general(false, false, false), "GENERAL", 0), // nothing
            // TECHNICAL: title12 desc14 steps12 expected12 actual12 context12 evidence12 diag14
            Arguments.of(technicalFull(), "TECHNICAL", 100),
            Arguments.of(technicalSparse(), "TECHNICAL", 38),   // title+desc+category(context)
            Arguments.of(technicalShortLogs(), "TECHNICAL", 50) // above + evidence (logs<12)
        );
    }

    private static Bug general(boolean title, boolean desc, boolean evidence) {
        Bug b = base("GENERAL");
        if (title) b.setTitle(GOOD_TITLE);
        if (desc) b.setDescription(GOOD_DESC);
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

    // ---- gibberish gate ------------------------------------------------------

    @Test
    @DisplayName("A report full of gibberish is capped low even when every field is filled")
    void gibberishReportIsCappedLow() {
        Bug b = base("TECHNICAL");
        b.setTitle("daksldnalnsalfnasfljnads kfndpknv aofshj");
        b.setDescription("djbfnoiwjehdfuow ejlhsdfou ewjlhdf nouweHFD ouwjelHFOUEJQ");
        b.setSteps("IJQEFOJHNBIJHOUBIHKJLKIHUGYVHJKJYIHKJ QFNJEOQJBFNOJ");
        b.setExpected("FNJksadnfijlkweblfibwek");
        b.setActual("febhkf iwhkbsdfkhadbfhka");
        b.setCategory("API/Backend");
        b.setLogs("jlacnj kbdlskjf hcbdsikjhco ajlshd ocjldsn ovjch daos");
        var r = svc.evaluate(b);
        assertTrue(r.score() <= 15, "gibberish should be capped low, was " + r.score());
        assertEquals("Poor", r.grade());
    }

    // ---- selected-but-not-uploaded evidence lights up the preview ------------

    @Test
    @DisplayName("A picked-but-not-uploaded screenshot satisfies the evidence rule in preview")
    void pendingEvidenceCountsInPreview() {
        Bug b = base("GENERAL");
        b.setTitle(GOOD_TITLE);
        b.setDescription(GOOD_DESC);
        // no logs, no attachments - but the reporter has selected a screenshot
        assertEquals(70, svc.score(b), "title+desc only, evidence still missing");
        b.setPendingEvidence(true);
        assertEquals(100, svc.score(b), "selected screenshot now counts as evidence");
    }
}
