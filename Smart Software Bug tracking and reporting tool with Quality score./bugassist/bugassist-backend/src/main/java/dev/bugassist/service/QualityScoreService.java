package dev.bugassist.service;

import dev.bugassist.domain.Bug;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

// Scores a bug report's quality out of 100. General users get a lighter checklist
// (title, description, category, evidence) since they can't be expected to fill in
// technical fields; technical reports go through the fuller checklist. Both scales
// normalise to 0-100 so they stay comparable.
// Essential 7: bug report quality score (transparent rule-based 0-100)
// Desirable 4: every Rule carries its own label + points so the UI can explain the score
// Extra (beyond the brief): the GENERAL vs TECHNICAL reporter modes (two rule sets)
@Service
public class QualityScoreService {

    public static final String GENERAL = "GENERAL";
    public static final String TECHNICAL = "TECHNICAL";

    public record Rule(String key, String label, int points, Predicate<Bug> test) { }

    public record Result(int score, String grade, int earned, int max, String ruleset,
                         List<Rule> passed, List<Rule> missing) { }

    // ---- shared text helpers -------------------------------------------------

    private static boolean has(String s, int min) {
        return s != null && s.trim().length() >= min;
    }
    private static boolean notBlank(String s) { return s != null && !s.isBlank(); }
    private static int lines(String s) {
        if (s == null || s.isBlank()) return 0;
        int n = 0;
        for (String l : s.split("\n")) if (!l.trim().isEmpty()) n++;
        return n;
    }

    /** description present and not keyboard-mashed / placeholder text. */
    private static boolean understandable(Bug b) {
        return has(b.getDescription(), 20) && !GibberishDetector.looksGibberish(b.getDescription(), 0.4);
    }
    /** environment (browser or device) OR a category provides context. */
    private static boolean context(Bug b) {
        return notBlank(b.getCategory()) || notBlank(b.getBrowser()) || notBlank(b.getDevice());
    }
    /** at least one form of concrete evidence: a real/selected attachment or pasted logs / note. */
    private static boolean evidence(Bug b) {
        return !b.getAttachments().isEmpty() || b.isPendingEvidence() || has(b.getLogs(), 1);
    }
    private static String nz(String s) { return s == null ? "" : s; }
    /** extra detail that actually helps diagnosis: real logs / stack traces. */
    private static boolean diagnostics(Bug b) {
        return has(b.getLogs(), 12);
    }

    // ---- rule sets -----------------------------------------------------------

    // GENERAL: just the basics a non-technical user can give - no steps/expected/actual/logs,
    // and no technical "category" (a general user shouldn't have to know Backend vs Frontend).
    // A screenshot is the main piece of evidence we ask them for.
    private final List<Rule> generalRules = List.of(
        new Rule("title",       "Clear title present",                 30, b -> has(b.getTitle(), 8)),
        new Rule("description", "Understandable problem statement",    40, QualityScoreService::understandable),
        new Rule("evidence",    "Screenshot / evidence added",         30, QualityScoreService::evidence)
    );

    // TECHNICAL: the full checklist for a technical reporter
    private final List<Rule> technicalRules = List.of(
        new Rule("title",       "Clear title present",                 12, b -> has(b.getTitle(), 14)),
        new Rule("description", "Understandable problem statement",    14, QualityScoreService::understandable),
        new Rule("steps",       "Reproduction steps provided",         12, b -> lines(b.getSteps()) >= 1),
        new Rule("expected",    "Expected result provided",            12, b -> has(b.getExpected(), 4)),
        new Rule("actual",      "Actual result provided",              12, b -> has(b.getActual(), 4)),
        new Rule("context",     "Environment / category provided",     12, QualityScoreService::context),
        new Rule("evidence",    "Useful evidence (attachment or logs)",12, QualityScoreService::evidence),
        new Rule("diagnostics", "Diagnostic detail (logs / stack trace)", 14, QualityScoreService::diagnostics)
    );

    /** Classify by the report's reporter type (GENERAL vs TECHNICAL; default TECHNICAL). */
    public String classify(Bug bug) {
        return GENERAL.equalsIgnoreCase(bug.getReportMode()) ? GENERAL : TECHNICAL;
    }

    // Essential 7: runs every rule and hands back the pass/fail breakdown + 0-100 score
    public Result evaluate(Bug bug) {
        String ruleset = classify(bug);
        List<Rule> set = ruleset.equals(GENERAL) ? generalRules : technicalRules;
        int earned = 0, max = 0;
        List<Rule> passed = new ArrayList<>(), missing = new ArrayList<>();
        for (Rule r : set) {
            max += r.points();
            if (r.test().test(bug)) { earned += r.points(); passed.add(r); }
            else missing.add(r);
        }
        int score = Math.round((earned / (float) max) * 100);
        // gibberish gate: a report whose title/description/steps are keyboard-mash can't score
        // "Excellent" just because every box is filled - cap it low so the score reflects that
        // it's unreadable, not just that the fields are non-empty
        String prose = nz(bug.getTitle()) + " " + nz(bug.getDescription()) + " " + nz(bug.getSteps());
        if (GibberishDetector.looksGibberish(prose, 0.4)) {
            score = Math.min(score, 15);
        }
        String grade = score >= 85 ? "Excellent" : score >= 65 ? "Good" : score >= 45 ? "Fair" : "Poor";
        return new Result(score, grade, earned, max, ruleset, passed, missing);
    }

    public int score(Bug bug) { return evaluate(bug).score(); }
}
