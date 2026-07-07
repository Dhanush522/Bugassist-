package dev.bugassist.service;

import dev.bugassist.domain.Bug;
import dev.bugassist.domain.Frequency;
import dev.bugassist.domain.Priority;
import dev.bugassist.domain.Severity;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Rule Engine 3 — Priority classification (essential req #12, desirable #4).
 * Combines severity, frequency, sensitive category and high-impact keywords
 * into a score, then maps the score to a priority band. Firing reasons are
 * returned so the decision is explainable.
 */
@Service
public class PriorityClassificationService {

    private static final Set<String> CRITICAL_CATS =
        Set.of("Security", "Payments", "Authentication", "Database");

    private static final Pattern IMPACT = Pattern.compile(
        "\\b(crash|data loss|cannot login|down|outage|500|breach|leak|corrupt)\\b");

    public record Result(Priority level, int points, List<String> reasons) { }

    public Result classify(Bug bug) {
        int pts = 0;
        List<String> reasons = new ArrayList<>();

        if (bug.getSeverity() != null) {
            int s = switch (bug.getSeverity()) {
                case BLOCKER -> 40; case MAJOR -> 26; case MINOR -> 12; case TRIVIAL -> 4;
            };
            pts += s;
            reasons.add("Severity \"" + label(bug.getSeverity()) + "\" (+" + s + ")");
        }
        if (bug.getFrequency() != null) {
            int f = switch (bug.getFrequency()) {
                case ALWAYS -> 22; case OFTEN -> 15; case SOMETIMES -> 8; case RARELY -> 3;
            };
            pts += f;
            reasons.add("Reproduces \"" + label(bug.getFrequency()) + "\" (+" + f + ")");
        }
        if (bug.getCategory() != null && CRITICAL_CATS.contains(bug.getCategory())) {
            pts += 18;
            reasons.add("Sensitive area \"" + bug.getCategory() + "\" (+18)");
        }
        String text = ((bug.getTitle() == null ? "" : bug.getTitle()) + " " +
                       (bug.getDescription() == null ? "" : bug.getDescription())).toLowerCase();
        if (IMPACT.matcher(text).find()) {
            pts += 14;
            reasons.add("High-impact keywords detected (+14)");
        }

        Priority level = pts >= 60 ? Priority.CRITICAL
                       : pts >= 42 ? Priority.HIGH
                       : pts >= 24 ? Priority.MEDIUM
                       : Priority.LOW;
        return new Result(level, pts, reasons);
    }

    private static String label(Enum<?> e) {
        String n = e.name().toLowerCase();
        return Character.toUpperCase(n.charAt(0)) + n.substring(1);
    }
}
