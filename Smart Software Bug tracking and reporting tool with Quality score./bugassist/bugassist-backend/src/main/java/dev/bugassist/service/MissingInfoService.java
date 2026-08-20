package dev.bugassist.service;

import dev.bugassist.domain.Bug;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/**
 * Supports the pre-submission missing-information check (essential req #6).
 * Required fields block submission; recommended fields are surfaced as
 * non-blocking prompts.
 */
@Service
public class MissingInfoService {

    public record Field(String key, String label) { }

    private record Check(String key, String label, Predicate<Bug> present) { }

    private static boolean filled(String s) { return s != null && !s.trim().isEmpty(); }

    private static boolean isGeneral(Bug bug) {
        return "GENERAL".equalsIgnoreCase(bug.getReportMode());
    }

    /**
     * Technical reporters must supply the full structured detail. General
     * (public) reporters are only blocked on the essentials — per the brief,
     * the public "may miss information crucial to recreate the bug", so instead
     * of blocking them, the adaptive interview chases the deeper detail after
     * submission.
     */
    private final List<Check> requiredTechnical = List.of(
        new Check("title",       "Title",               b -> filled(b.getTitle())),
        new Check("description", "Description",          b -> filled(b.getDescription())),
        new Check("steps",       "Steps to reproduce",   b -> filled(b.getSteps())),
        new Check("expected",    "Expected result",      b -> filled(b.getExpected())),
        new Check("actual",      "Actual result",        b -> filled(b.getActual())),
        new Check("category",    "Category",             b -> filled(b.getCategory()))
    );

    private final List<Check> requiredGeneral = List.of(
        new Check("title",       "Title",               b -> filled(b.getTitle())),
        new Check("description", "Description",          b -> filled(b.getDescription())),
        new Check("category",    "Category",             b -> filled(b.getCategory()))
    );

    private final List<Check> recommended = List.of(
        new Check("steps",       "Steps to reproduce",       b -> filled(b.getSteps())),
        new Check("expected",    "Expected result",          b -> filled(b.getExpected())),
        new Check("actual",      "Actual result",            b -> filled(b.getActual())),
        new Check("browser",     "Browser",                  b -> filled(b.getBrowser())),
        new Check("device",      "Device type",              b -> filled(b.getDevice())),
        new Check("logs",        "Logs / error messages",    b -> filled(b.getLogs())),
        new Check("attachments", "Screenshot / file evidence", b -> !b.getAttachments().isEmpty())
    );

    public List<Field> missingRequired(Bug bug) {
        List<Field> out = new ArrayList<>();
        for (Check c : (isGeneral(bug) ? requiredGeneral : requiredTechnical)) {
            if (!c.present().test(bug)) out.add(new Field(c.key(), c.label()));
        }
        return out;
    }

    public List<Field> missingRecommended(Bug bug) {
        List<Field> out = new ArrayList<>();
        for (Check c : recommended) if (!c.present().test(bug)) out.add(new Field(c.key(), c.label()));
        return out;
    }
}
