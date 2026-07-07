package dev.bugassist.service;

import dev.bugassist.domain.Bug;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/**
 * Rule Engine 1 — Bug Report Quality Score (essential req #7, desirable #4).
 * Each rule contributes weighted points. The breakdown is returned so the
 * score is fully explainable rather than a black box.
 */
@Service
public class QualityScoreService {

    public record Rule(String key, String label, int points, Predicate<Bug> test) { }

    public record Result(int score, String grade, int earned, int max,
                         List<Rule> passed, List<Rule> missing) { }

    private static boolean has(String s, int min) {
        return s != null && s.trim().length() >= min;
    }
    private static int lines(String s) {
        if (s == null || s.isBlank()) return 0;
        int n = 0;
        for (String l : s.split("\n")) if (!l.trim().isEmpty()) n++;
        return n;
    }

    private final List<Rule> rules = List.of(
        new Rule("title",       "Descriptive title (>=8 chars)",       8,  b -> has(b.getTitle(), 8)),
        new Rule("description", "Detailed description (>=40 chars)",   16, b -> has(b.getDescription(), 40)),
        new Rule("steps",       "Steps to reproduce (>=2 lines)",      20, b -> lines(b.getSteps()) >= 2),
        new Rule("expected",    "Expected result provided",            12, b -> has(b.getExpected(), 6)),
        new Rule("actual",      "Actual result provided",              12, b -> has(b.getActual(), 6)),
        new Rule("environment", "Environment details (browser+device)",10, b -> notBlank(b.getBrowser()) && notBlank(b.getDevice())),
        new Rule("category",    "Category selected",                   6,  b -> notBlank(b.getCategory())),
        new Rule("severity",    "Severity indicated",                  4,  b -> b.getSeverity() != null),
        new Rule("evidence",    "Screenshot / file evidence attached", 8,  b -> !b.getAttachments().isEmpty()),
        new Rule("logs",        "Logs or error messages included",     4,  b -> has(b.getLogs(), 1))
    );

    private static boolean notBlank(String s) { return s != null && !s.isBlank(); }

    public Result evaluate(Bug bug) {
        int earned = 0, max = 0;
        List<Rule> passed = new ArrayList<>(), missing = new ArrayList<>();
        for (Rule r : rules) {
            max += r.points();
            if (r.test().test(bug)) { earned += r.points(); passed.add(r); }
            else missing.add(r);
        }
        int score = Math.round((earned / (float) max) * 100);
        String grade = score >= 85 ? "Excellent" : score >= 65 ? "Good" : score >= 45 ? "Fair" : "Poor";
        return new Result(score, grade, earned, max, passed, missing);
    }

    public int score(Bug bug) { return evaluate(bug).score(); }
}
