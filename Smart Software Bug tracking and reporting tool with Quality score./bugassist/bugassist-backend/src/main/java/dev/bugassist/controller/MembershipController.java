package dev.bugassist.controller;

import dev.bugassist.domain.MembershipAction;
import dev.bugassist.dto.MembershipRequestDto;
import dev.bugassist.service.MembershipService;
import dev.bugassist.service.MembershipService.ProjectMembershipView;
import dev.bugassist.service.ServiceSupport;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api")
public class MembershipController {

    private final MembershipService membershipService;

    public MembershipController(MembershipService membershipService) {
        this.membershipService = membershipService;
    }

    public record ChangeRequestBody(String userId, String action) { }

    /** Admin requests to add/remove a user; creates a PENDING request + notifies the user. */
    @PostMapping("/projects/{projectId}/membership")
    public MembershipRequestDto requestChange(@PathVariable String projectId,
                                              @RequestBody ChangeRequestBody body) {
        MembershipAction action = ServiceSupport.parseEnum(MembershipAction.class,
                body == null ? null : body.action());
        return membershipService.requestChange(projectId, body == null ? null : body.userId(), action);
    }

    /** Admin: active members + all change requests for a project. */
    @GetMapping("/projects/{projectId}/membership")
    public ProjectMembershipView projectMembership(@PathVariable String projectId) {
        return membershipService.projectMembership(projectId);
    }

    /** The current user's own membership requests (in-app notifications), newest first. */
    @GetMapping("/me/membership-requests")
    public List<MembershipRequestDto> myRequests() {
        return membershipService.myRequests();
    }

    @PostMapping("/membership-requests/{id}/confirm")
    public MembershipRequestDto confirm(@PathVariable String id) {
        return membershipService.confirm(id);
    }

    @PostMapping("/membership-requests/{id}/decline")
    public MembershipRequestDto decline(@PathVariable String id) {
        return membershipService.decline(id);
    }
}
