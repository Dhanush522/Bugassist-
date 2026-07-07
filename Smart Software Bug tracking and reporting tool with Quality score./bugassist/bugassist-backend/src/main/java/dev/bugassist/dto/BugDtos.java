package dev.bugassist.dto;

import dev.bugassist.domain.*;
import jakarta.validation.constraints.NotBlank;

import java.time.Instant;
import java.util.List;

public class BugDtos {

    /** Payload to create a bug. Enum fields are optional strings mapped leniently. */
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
            /** When true, submission proceeds even if required fields are missing is NOT allowed;
             *  this flag only bypasses the recommended-field prompts. */
            boolean acknowledgeRecommended) { }

    public record CommentRequest(@NotBlank String text) { }

    public record UpdateStatusRequest(@NotBlank String status) { }

    public record AssignRequest(String developerId) { }

    public record MarkDuplicateRequest(@NotBlank String originalBugId) { }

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

    /** Full bug view. */
    public record BugDto(
            String id, String reference, String projectId, String projectKey,
            UserDto reporter, UserDto assignee,
            String title, String description, String steps, String expected, String actual,
            String browser, String device, String category, String severity, String frequency,
            String logs, String status, String priority, int quality, String duplicateOf,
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
                    b.getQuality(), b.getDuplicateOf(), b.getCreatedAt(), b.getUpdatedAt(),
                    b.getComments().stream().map(CommentDto::from).toList(),
                    b.getActivities().stream().map(ActivityDto::from).toList(),
                    b.getAttachments().stream().map(AttachmentDto::from).toList());
        }
    }

    /** Quality breakdown line. */
    public record QualityRuleDto(String key, String label, int points, boolean passed) { }

    public record QualityDto(int score, String grade, int earned, int max, List<QualityRuleDto> rules) { }

    public record FieldDto(String key, String label) { }

    public record DuplicateMatchDto(BugSummaryDto bug, int similarity) { }

    public record BugSummaryDto(String id, String reference, String title, String status) {
        public static BugSummaryDto from(Bug b) {
            String ref = b.getProject().getProjectKey() + "-" +
                    b.getId().substring(Math.max(0, b.getId().length() - 4));
            return new BugSummaryDto(b.getId(), ref, b.getTitle(), b.getStatus().name());
        }
    }

    public record PriorityDto(String level, int points, List<String> reasons) { }

    public record DeveloperSuggestionDto(UserDto developer, int score, long openLoad, List<String> reasons) { }

    /** Combined triage panel for a bug. */
    public record TriageDto(PriorityDto priority,
                            List<DeveloperSuggestionDto> suggestions,
                            List<DuplicateMatchDto> duplicates) { }

    /** Response after attempting to create a bug when required fields are missing. */
    public record MissingInfoResponse(List<FieldDto> missingRequired,
                                      List<FieldDto> missingRecommended) { }
}
