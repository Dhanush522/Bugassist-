package dev.bugassist.dto;

import dev.bugassist.domain.MembershipChangeRequest;

import java.time.Instant;

// Essential 2 (team management): view of a membership change request - doubles as the in-app notification too
public record MembershipRequestDto(
        String id,
        String projectId,
        String projectKey,
        String projectName,
        String action,
        String status,
        String initiatedByName,
        String targetUserName,
        Instant createdAt,
        Instant resolvedAt) {

    public static MembershipRequestDto from(MembershipChangeRequest r) {
        return new MembershipRequestDto(
                r.getId(),
                r.getProject().getId(),
                r.getProject().getProjectKey(),
                r.getProject().getName(),
                r.getAction().name(),
                r.getStatus().name(),
                r.getInitiatedBy().getName(),
                r.getTargetUser().getName(),
                r.getCreatedAt(),
                r.getResolvedAt());
    }
}
