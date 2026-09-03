package dev.bugassist.controller;

import dev.bugassist.domain.MembershipAction;
import dev.bugassist.dto.MembershipRequestDto;
import dev.bugassist.service.MembershipService;
import dev.bugassist.service.MembershipService.ProjectMembershipView;
import dev.bugassist.service.ServiceSupport;
import org.springframework.web.bind.annotation.*;

import java.util.List;

// Essential 4: project membership - who belongs to which project
// Extra (beyond the brief): the add/remove needs the user to confirm first (approval workflow)
@RestController
@RequestMapping("/api")
public class MembershipController {

    private final MembershipService membershipService;

    public MembershipController(MembershipService membershipService) {
        this.membershipService = membershipService;
    }

    public record ChangeRequestBody(String userId, String action) { }

    // Extra: admin asks to add/remove someone - doesn't happen straight away,
    // it makes a PENDING request and pings the user to confirm
    @PostMapping("/projects/{projectId}/membership")
    public MembershipRequestDto requestChange(@PathVariable String projectId,
                                              @RequestBody ChangeRequestBody body) {
        MembershipAction action = ServiceSupport.parseEnum(MembershipAction.class,
                body == null ? null : body.action());
        return membershipService.requestChange(projectId, body == null ? null : body.userId(), action);
    }

    // Essential 4: admin view - who's currently a member + any pending change requests
    @GetMapping("/projects/{projectId}/membership")
    public ProjectMembershipView projectMembership(@PathVariable String projectId) {
        return membershipService.projectMembership(projectId);
    }

    // Extra: my own pending requests, newest first - shows up as in-app notifications
    @GetMapping("/me/membership-requests")
    public List<MembershipRequestDto> myRequests() {
        return membershipService.myRequests();
    }

    // Extra: user says yes to the change
    @PostMapping("/membership-requests/{id}/confirm")
    public MembershipRequestDto confirm(@PathVariable String id) {
        return membershipService.confirm(id);
    }

    // Extra: user says no
    @PostMapping("/membership-requests/{id}/decline")
    public MembershipRequestDto decline(@PathVariable String id) {
        return membershipService.decline(id);
    }
}
