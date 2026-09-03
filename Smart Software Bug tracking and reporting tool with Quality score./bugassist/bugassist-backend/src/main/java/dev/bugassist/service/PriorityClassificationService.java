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

// Scores a bug from severity, frequency, sensitive category and impact keywords,
// then maps the score to a priority band. Reasons come back too so it's clear why.
// Essential 12: rule-based triage engine (the priority-classification part)
// Desirable 4: every point added gets a matching reason string for the UI
@Service
public class PriorityClassificationService {

    private static final Set<String> CRITICAL_CATS =
        Set.of("Security", "Payments", "Authentication", "Database");

    private static final Pattern IMPACT = Pattern.compile(
        "\\b(crash|data loss|cannot login|down|outage|500|breach|leak|corrupt)\\b");

    public record Result(Priority level, int points, List<String> reasons) { }

    // Essential 12: the actual priority classifier - adds up points, maps to a band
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

    // priority de-inflation: reporters tend to over-rate severity (everything feels
    // urgent to them), so this works out a priority from signals they don't control
    // - frequency, area, impact keywords - and flags it when their severity claim
    // doesn't match up.

    public record Deinflation(String reporterSeverity, Priority reporterImplied,
                              Priority groundedPriority, boolean inflated, String note) { }

    private static int rank(Priority p) {
        return switch (p) { case CRITICAL -> 3; case HIGH -> 2; case MEDIUM -> 1; case LOW -> 0; };
    }

    // maps the reporter's own severity choice to a priority, on its own
    private Priority impliedFromSeverity(Severity s) {
        if (s == null) return Priority.LOW;
        return switch (s) {
            case BLOCKER -> Priority.CRITICAL;
            case MAJOR   -> Priority.HIGH;
            case MINOR   -> Priority.MEDIUM;
            case TRIVIAL -> Priority.LOW;
        };
    }

    // Desirable 4: flags when the reporter over-rated severity vs the grounded signals
    public Deinflation deinflation(Bug bug) {
        // this score deliberately leaves out the reporter's own severity rating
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
