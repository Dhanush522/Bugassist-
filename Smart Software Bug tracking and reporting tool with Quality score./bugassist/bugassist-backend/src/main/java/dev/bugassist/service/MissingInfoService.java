package dev.bugassist.service;

import dev.bugassist.domain.Bug;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

// Checks a report for missing fields before submit - required ones block, recommended
// ones just show as a soft prompt.
// Essential 6: missing-information check before submit
// Extra (beyond the brief): GENERAL reporters only get blocked on the essentials
@Service
public class MissingInfoService {

    public record Field(String key, String label) { }

    private record Check(String key, String label, Predicate<Bug> present) { }

    private static boolean filled(String s) { return s != null && !s.trim().isEmpty(); }

    private static boolean isGeneral(Bug bug) {
        return "GENERAL".equalsIgnoreCase(bug.getReportMode());
    }

    // technical reporters need the full structured detail; general users only get
    // blocked on the essentials - the interview chases the rest after submit
    private final List<Check> requiredTechnical = List.of(
        new Check("title",       "Title",               b -> filled(b.getTitle())),
        new Check("description", "Description",          b -> filled(b.getDescription())),
        new Check("steps",       "Steps to reproduce",   b -> filled(b.getSteps())),
        new Check("expected",    "Expected result",      b -> filled(b.getExpected())),
        new Check("actual",      "Actual result",        b -> filled(b.getActual())),
        new Check("category",    "Category",             b -> filled(b.getCategory()))
    );

    // a general (non-technical) user only has to give a title and a description - no technical
    // category (Backend/Frontend etc.), steps or logs. The post-submit interview chases the rest.
    private final List<Check> requiredGeneral = List.of(
        new Check("title",       "Title",               b -> filled(b.getTitle())),
        new Check("description", "Description",          b -> filled(b.getDescription()))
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

    // Essential 6: these are the ones that actually block submission
    public List<Field> missingRequired(Bug bug) {
        List<Field> out = new ArrayList<>();
        for (Check c : (isGeneral(bug) ? requiredGeneral : requiredTechnical)) {
            if (!c.present().test(bug)) out.add(new Field(c.key(), c.label()));
        }
        return out;
    }

    // Essential 6: the soft "you might want to add..." prompts (don't block)
    public List<Field> missingRecommended(Bug bug) {
        List<Field> out = new ArrayList<>();
        for (Check c : recommended) if (!c.present().test(bug)) out.add(new Field(c.key(), c.label()));
        return out;
    }
}
