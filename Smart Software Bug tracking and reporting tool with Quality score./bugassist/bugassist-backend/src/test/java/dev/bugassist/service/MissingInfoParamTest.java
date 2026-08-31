package dev.bugassist.service;

import dev.bugassist.domain.Bug;
import dev.bugassist.service.MissingInfoService.Field;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

// Tests for MissingInfoService - TECHNICAL reporters need the full structured detail,
// GENERAL reporters only need the essentials. Recommended fields never block submission.
class MissingInfoParamTest {

    private final MissingInfoService svc = new MissingInfoService();

    private static Set<String> keys(List<Field> fs) {
        return fs.stream().map(Field::key).collect(Collectors.toSet());
    }

    private static Bug bug(String mode, String... filled) {
        Bug b = new Bug();
        b.setReportMode(mode);
        Set<String> set = Set.of(filled);
        if (set.contains("title")) b.setTitle("A clear title");
        if (set.contains("description")) b.setDescription("A description of the issue");
        if (set.contains("steps")) b.setSteps("1. reproduce");
        if (set.contains("expected")) b.setExpected("works");
        if (set.contains("actual")) b.setActual("fails");
        if (set.contains("category")) b.setCategory("UI");
        if (set.contains("browser")) b.setBrowser("Chrome");
        if (set.contains("device")) b.setDevice("Desktop");
        if (set.contains("logs")) b.setLogs("stack trace");
        return b;
    }

    static Stream<Arguments> requiredCases() {
        return Stream.of(
            // mode, filled fields, expected missing-required keys
            Arguments.of(bug("TECHNICAL"), Set.of("title", "description", "steps", "expected", "actual", "category")),
            Arguments.of(bug("TECHNICAL", "title"), Set.of("description", "steps", "expected", "actual", "category")),
            Arguments.of(bug("TECHNICAL", "title", "description", "category"), Set.of("steps", "expected", "actual")),
            Arguments.of(bug("TECHNICAL", "title", "description", "steps", "expected", "actual", "category"), Set.of()),
            Arguments.of(bug("GENERAL"), Set.of("title", "description", "category")),
            Arguments.of(bug("GENERAL", "title", "description", "category"), Set.of()),
            // GENERAL never requires the technical fields even when they are absent
            Arguments.of(bug("GENERAL", "title", "description", "category", "browser"), Set.of()),
            // null mode is treated as TECHNICAL
            Arguments.of(bug(null, "title", "description"), Set.of("steps", "expected", "actual", "category"))
        );
    }

    @ParameterizedTest
    @DisplayName("missingRequired reflects the mode-specific required checklist")
    @MethodSource("requiredCases")
    void missingRequired(Bug bug, Set<String> expected) {
        assertEquals(expected, keys(svc.missingRequired(bug)));
    }

    static Stream<Arguments> recommendedCases() {
        return Stream.of(
            // an empty report is missing every recommended field
            Arguments.of(bug("TECHNICAL"),
                Set.of("steps", "expected", "actual", "browser", "device", "logs", "attachments")),
            // with structured detail + env + logs supplied, only attachments remain (no file added)
            Arguments.of(bug("TECHNICAL", "steps", "expected", "actual", "browser", "device", "logs"),
                Set.of("attachments")),
            // a general empty report surfaces the same recommended prompts
            Arguments.of(bug("GENERAL"),
                Set.of("steps", "expected", "actual", "browser", "device", "logs", "attachments"))
        );
    }

    @ParameterizedTest
    @DisplayName("missingRecommended surfaces every unfilled non-blocking prompt")
    @MethodSource("recommendedCases")
    void missingRecommended(Bug bug, Set<String> expected) {
        assertEquals(expected, keys(svc.missingRecommended(bug)));
    }

    @org.junit.jupiter.api.Test
    @DisplayName("Attachments are always a recommended prompt while none are attached")
    void attachmentsAlwaysRecommendedWhenEmpty() {
        assertTrue(keys(svc.missingRecommended(bug("TECHNICAL"))).contains("attachments"));
    }
}
