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

    /* ----------------------------------------------------------------------
     * Priority de-inflation (advanced feature).
     *
     * Research: reporters self-assess *severity* (their experienced impact),
     * which drives priority inflation ("when everything is high priority,
     * nothing is"). Severity and priority are different things — severity is
     * the reporter's impact, priority is business importance. This method
     * computes a *grounded* priority from signals the reporter does NOT control
     * (frequency, area sensitivity, impact keywords) and compares it to what
     * the reporter's severity alone would imply, flagging over-claims.
     * -------------------------------------------------------------------- */

    public record Deinflation(String reporterSeverity, Priority reporterImplied,
                              Priority groundedPriority, boolean inflated, String note) { }

    private static int rank(Priority p) {
        return switch (p) { case CRITICAL -> 3; case HIGH -> 2; case MEDIUM -> 1; case LOW -> 0; };
    }

    /** Priority implied by the reporter's self-assessed severity alone. */
    private Priority impliedFromSeverity(Severity s) {
        if (s == null) return Priority.LOW;
        return switch (s) {
            case BLOCKER -> Priority.CRITICAL;
            case MAJOR   -> Priority.HIGH;
            case MINOR   -> Priority.MEDIUM;
            case TRIVIAL -> Priority.LOW;
        };
    }

    public Deinflation deinflation(Bug bug) {
        // Grounded score deliberately EXCLUDES the reporter's severity.
        int g = 0;
        if (bug.getFrequency() != null) {
            g += switch (bug.getFrequency()) {
                case ALWAYS -> 22; case OFTEN -> 15; case SOMETIMES -> 8; case RARELY -> 3;
            };
        }
        if (bug.getCategory() != null && CRITICAL_CATS.contains(bug.getCategory())) g += 18;
        String text = ((bug.getTitle() == null ? "" : bug.getTitle()) + " " +
                       (bug.getDescription() == null ? "" : bug.getDescription())).toLowerCase();
        if (IMPACT.matcher(text).find()) g += 14;

        Priority grounded = g >= 40 ? Priority.CRITICAL
                          : g >= 26 ? Priority.HIGH
                          : g >= 12 ? Priority.MEDIUM
                          : Priority.LOW;

        Priority implied = impliedFromSeverity(bug.getSeverity());
        boolean inflated = rank(implied) - rank(grounded) >= 2;

        String note;
        if (bug.getSeverity() == null) {
            note = "No severity stated by the reporter; grounded priority is " + label(grounded) + ".";
        } else if (inflated) {
            note = "Reporter marked severity \"" + label(bug.getSeverity()) + "\" (implies " + label(implied)
                 + "), but grounded signals — frequency, area sensitivity and impact wording — support only "
                 + label(grounded) + ". Worth re-checking before prioritising.";
        } else {
            note = "Reporter's severity is consistent with the grounded signals (" + label(grounded) + ").";
        }
        return new Deinflation(bug.getSeverity() == null ? null : label(bug.getSeverity()),
                implied, grounded, inflated, note);
    }

    private static String label(Enum<?> e) {
        String n = e.name().toLowerCase();
        return Character.toUpperCase(n.charAt(0)) + n.substring(1);
    }
}
