package dev.bugassist.dto;

import dev.bugassist.domain.*;
import jakarta.validation.constraints.NotBlank;

import java.time.Instant;
import java.util.List;

// all the request/response shapes for the bug API in one place - the report form,
// the quality breakdown, the triage bundle, the interview, etc.
// Essential 5: structured bug reporting (the create-report payload + full bug view)
public class BugDtos {

    // payload for creating a bug - enum fields just come in as strings, mapped loosely
    public record CreateBugRequest(
            @NotBlank String projectId,
            String title,
            String description,
            String steps,
            String expected,
            String actual,
            String browser,
            String device,
            String category,
            String severity,
            String frequency,
            String logs,
            // "GENERAL" or "TECHNICAL" (default) form mode
            String reportMode,
            // true = skip the recommended-fields nudge; required fields still block submission
            boolean acknowledgeRecommended,
            // live preview only: reporter has picked a screenshot/file but not uploaded it yet,
            // so the evidence rule can light up on screen before submit
            boolean hasEvidence) { }

    public record CommentRequest(@NotBlank String text) { }

    public record UpdateStatusRequest(@NotBlank String status) { }

    public record AssignRequest(String developerId) { }

    public record MarkDuplicateRequest(@NotBlank String originalBugId) { }

    public record MarkRelatedRequest(@NotBlank String otherBugId) { }

    public record ExternalLinkRequest(String url) { }

    public record RequestInfoRequest(String otherBugId, String message) { }

    public record InterviewAnswerDto(String topic, String question, String answer) { }

    public record InterviewAnswersRequest(List<InterviewAnswerDto> answers) { }

    public record CommentDto(String id, UserDto author, String text, Instant createdAt) {
        public static CommentDto from(Comment c) {
            return new CommentDto(c.getId(), UserDto.from(c.getAuthor()), c.getText(), c.getCreatedAt());
        }
    }

    public record ActivityDto(String id, UserDto actor, String type, String text, Instant createdAt) {
        public static ActivityDto from(Activity a) {
            return new ActivityDto(a.getId(),
                    a.getActor() == null ? null : UserDto.from(a.getActor()),
                    a.getType(), a.getText(), a.getCreatedAt());
        }
    }

    public record AttachmentDto(String id, String filename, String contentType, long size) {
        public static AttachmentDto from(Attachment a) {
            return new AttachmentDto(a.getId(), a.getFilename(), a.getContentType(), a.getSize());
        }
    }

    // full bug view sent to the frontend
    public record BugDto(
            String id, String reference, String projectId, String projectKey,
            UserDto reporter, UserDto assignee,
            String title, String description, String steps, String expected, String actual,
            String browser, String device, String category, String severity, String frequency,
            String logs, String status, String priority, int quality, String duplicateOf,
            String externalUrl,
            Instant createdAt, Instant updatedAt,
            List<CommentDto> comments, List<ActivityDto> activities, List<AttachmentDto> attachments) {

        public static BugDto from(Bug b) {
            String ref = b.getProject().getProjectKey() + "-" +
                    b.getId().substring(Math.max(0, b.getId().length() - 4));
            return new BugDto(
                    b.getId(), ref, b.getProject().getId(), b.getProject().getProjectKey(),
                    UserDto.from(b.getReporter()),
                    b.getAssignee() == null ? null : UserDto.from(b.getAssignee()),
                    b.getTitle(), b.getDescription(), b.getSteps(), b.getExpected(), b.getActual(),
                    b.getBrowser(), b.getDevice(), b.getCategory(),
                    b.getSeverity() == null ? null : b.getSeverity().name(),
                    b.getFrequency() == null ? null : b.getFrequency().name(),
                    b.getLogs(), b.getStatus().name(), b.getPriority().name(),
                    b.getQuality(), b.getDuplicateOf(), b.getExternalUrl(), b.getCreatedAt(), b.getUpdatedAt(),
                    b.getComments().stream().map(CommentDto::from).toList(),
                    b.getActivities().stream().map(ActivityDto::from).toList(),
                    b.getAttachments().stream().map(AttachmentDto::from).toList());
        }
    }

    // one row of the quality score breakdown (passed tells the UI to tick or cross it)
    // Essential 7: bug report quality score (the live per-rule checklist)
    public record QualityRuleDto(String key, String label, int points, boolean passed) { }

    public record QualityDto(int score, String grade, int earned, int max, String ruleset, List<QualityRuleDto> rules) { }

    public record FieldDto(String key, String label) { }

    // Essential 12: duplicate detection (a candidate + how similar it is)
    public record DuplicateMatchDto(BugSummaryDto bug, int similarity) { }

    public record BugSummaryDto(String id, String reference, String title, String status) {
        public static BugSummaryDto from(Bug b) {
            String ref = b.getProject().getProjectKey() + "-" +
                    b.getId().substring(Math.max(0, b.getId().length() - 4));
            return new BugSummaryDto(b.getId(), ref, b.getTitle(), b.getStatus().name());
        }
    }

    // Essential 12: priority classification. reasons = Desirable 4 (why this priority)
    public record PriorityDto(String level, int points, List<String> reasons) { }

    // Essential 12: developer suggestion. reasons = Desirable 4 (why this dev)
    public record DeveloperSuggestionDto(UserDto developer, int score, long openLoad,
                                         List<String> reasons, boolean skillMatch, int confidence) { }

    // compares what severity the reporter picked vs the priority we actually assigned
    public record DeinflationDto(String reporterSeverity, String reporterImplied,
                                 String groundedPriority, boolean inflated, String note) { }

    // where this bug should probably get routed
    public record RoutingDto(boolean routeToTriage, String reason) { }

    // one field comparison row for the duplicate-comparison view
    public record FieldDiffDto(String label, String valueThis, String valueOther, boolean same) { }

    // compares this bug against one other candidate duplicate
    // Essential 12 + Desirable 4: contrastive triage (why same / why different, with a reason)
    public record ContrastiveDto(BugSummaryDto other, int similarity,
                                 List<String> whySame, List<String> whyDifferent,
                                 List<FieldDiffDto> fields,
                                 String recommendation, String recommendationReason, int confidence) { }

    // all the triage info for one bug, bundled together
    // Essential 12: rule-based triage engine (priority + duplicates + dev suggestion, all in one)
    public record TriageDto(PriorityDto priority,
                            DeinflationDto deinflation,
                            List<DeveloperSuggestionDto> suggestions,
                            RoutingDto routing,
                            List<DuplicateMatchDto> duplicates,
                            List<ContrastiveDto> contrasts) { }

    // ---- adaptive interview ----
    // Extra (beyond the brief): follow-up interview that chases missing detail after submit
    public record InterviewQuestionDto(String topic, String question, int importance, String category) { }

    public record InterviewDto(String category, List<InterviewQuestionDto> questions) { }

    public record InterviewResultDto(int qualityBefore, int qualityAfter, BugDto bug) { }

    // summary of the report + comments - aiGenerated=false means it fell back to the rule-based version
    public record SummaryDto(String summary, boolean aiGenerated) { }

    // sent back when a bug submission is missing required fields
    // Essential 6: missing-information check (required blocks, recommended just nudge)
    public record MissingInfoResponse(List<FieldDto> missingRequired,
                                      List<FieldDto> missingRecommended) { }
}
