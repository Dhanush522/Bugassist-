package dev.bugassist.service;

import dev.bugassist.domain.*;
import dev.bugassist.dto.MembershipRequestDto;
import dev.bugassist.dto.UserDto;
import dev.bugassist.exception.ApiException;
import dev.bugassist.repository.MembershipChangeRequestRepository;
import dev.bugassist.repository.ProjectMembershipRepository;
import dev.bugassist.repository.ProjectRepository;
import dev.bugassist.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

// membership changes aren't silent - an admin's add/remove creates a PENDING request
// and notifies the user (email + in-app); it only actually applies once they confirm.
// Extra (beyond the brief): project membership + the confirm-before-it-applies approval flow
@Service
public class MembershipService {

    private static final DateTimeFormatter WHEN =
            DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm", Locale.ENGLISH).withZone(ZoneId.systemDefault());

    private final ProjectRepository projectRepo;
    private final UserRepository userRepo;
    private final ProjectMembershipRepository membershipRepo;
    private final MembershipChangeRequestRepository requestRepo;
    private final MailService mailService;
    private final NotificationService notificationService;

    public MembershipService(ProjectRepository projectRepo, UserRepository userRepo,
                             ProjectMembershipRepository membershipRepo,
                             MembershipChangeRequestRepository requestRepo,
                             MailService mailService,
                             NotificationService notificationService) {
        this.projectRepo = projectRepo;
        this.userRepo = userRepo;
        this.membershipRepo = membershipRepo;
        this.requestRepo = requestRepo;
        this.mailService = mailService;
        this.notificationService = notificationService;
    }

    // ---------- admin: request a change ----------

    @Transactional
    public MembershipRequestDto requestChange(String projectId, String userId, MembershipAction action) {
        User admin = ServiceSupport.currentUser();
        if (!ServiceSupport.isManager(admin.getRole())) {
            throw ApiException.forbidden("Only managers can change project membership.");
        }
        if (action == null) throw ApiException.badRequest("An action (ADD or REMOVE) is required.");

        Project project = projectRepo.findById(projectId)
                .orElseThrow(() -> ApiException.notFound("Project not found: " + projectId));
        User target = userRepo.findById(userId)
                .orElseThrow(() -> ApiException.notFound("User not found: " + userId));
        ServiceSupport.guardManagedTarget(admin, target);
        // no point raising a change a blocked/removed account can never log in to acknowledge
        if (target.isDeleted()) {
            throw ApiException.badRequest("That account has been removed.");
        }
        if (target.isBlocked()) {
            throw ApiException.badRequest(target.getName() + " is blocked - unblock them before changing membership.");
        }

        boolean isMember = membershipRepo.existsByUserAndProject(target, project);
        if (action == MembershipAction.ADD && isMember) {
            throw ApiException.conflict(target.getName() + " is already a member of " + project.getProjectKey() + ".");
        }
        if (action == MembershipAction.REMOVE && !isMember) {
            throw ApiException.badRequest(target.getName() + " is not a member of " + project.getProjectKey() + ".");
        }

        boolean duplicatePending = requestRepo.findByTargetUserAndStatus(target, MembershipStatus.PENDING).stream()
                .anyMatch(r -> r.getProject().getId().equals(project.getId()) && r.getAction() == action);
        if (duplicatePending) {
            throw ApiException.conflict("An identical pending request already exists for " + target.getName() + ".");
        }

        MembershipChangeRequest req = new MembershipChangeRequest(target, project, action, admin);
        requestRepo.save(req);

        notify(req);
        return MembershipRequestDto.from(req);
    }

    private void notify(MembershipChangeRequest req) {
        String verb = req.getAction() == MembershipAction.ADD ? "ADDED to" : "REMOVED from";
        String project = req.getProject().getName() + " (" + req.getProject().getProjectKey() + ")";
        String body = "Hi " + req.getTargetUser().getName() + ",\n\n"
                + req.getInitiatedBy().getName() + " has requested that you be " + verb
                + " the project " + project + ".\n"
                + "Requested on " + WHEN.format(req.getCreatedAt()) + ".\n\n"
                + "This change will NOT take effect until you confirm it. Please log in to "
                + "BugAssist and confirm (or decline) this change in your notifications.\n\n"
                + "— BugAssist";
        mailService.send(req.getTargetUser().getEmail(),
                "Action needed: you have been " + verb + " " + project, body);
    }

    // ---------- target user: confirm / decline ----------

    @Transactional
    public MembershipRequestDto confirm(String requestId) {
        MembershipChangeRequest req = requireOwnPending(requestId);

        User user = req.getTargetUser();
        Project project = req.getProject();
        if (req.getAction() == MembershipAction.ADD) {
            if (!membershipRepo.existsByUserAndProject(user, project)) {
                membershipRepo.save(new ProjectMembership(user, project));
            }
            // let the admins/PMs know a new member actually joined this project
            notificationService.notifyManagers(
                    user.getName() + " joined " + project.getName() + " (" + project.getProjectKey() + ")",
                    "/team");
        } else {
            if (membershipRepo.existsByUserAndProject(user, project)) {
                membershipRepo.deleteByUserAndProject(user, project);
            }
        }
        req.setStatus(MembershipStatus.CONFIRMED);
        req.setResolvedAt(Instant.now());
        requestRepo.save(req);
        return MembershipRequestDto.from(req);
    }

    @Transactional
    public MembershipRequestDto decline(String requestId) {
        MembershipChangeRequest req = requireOwnPending(requestId);
        req.setStatus(MembershipStatus.DECLINED);
        req.setResolvedAt(Instant.now());
        requestRepo.save(req);
        return MembershipRequestDto.from(req);
    }

    private MembershipChangeRequest requireOwnPending(String requestId) {
        MembershipChangeRequest req = requestRepo.findById(requestId)
                .orElseThrow(() -> ApiException.notFound("Request not found: " + requestId));
        User me = ServiceSupport.currentUser();
        if (!req.getTargetUser().getId().equals(me.getId())) {
            throw ApiException.forbidden("Only the affected user can resolve this request.");
        }
        if (req.getStatus() != MembershipStatus.PENDING) {
            throw ApiException.badRequest("This request has already been " + req.getStatus().name().toLowerCase() + ".");
        }
        return req;
    }

    // ---------- reads ----------

    // the current user's requests, newest first - these show up as in-app notifications
    public List<MembershipRequestDto> myRequests() {
        User me = ServiceSupport.currentUser();
        return requestRepo.findByTargetUserOrderByCreatedAtDesc(me).stream()
                .map(MembershipRequestDto::from).toList();
    }

    // admin only - active members plus the full change history for a project
    public ProjectMembershipView projectMembership(String projectId) {
        if (!ServiceSupport.isManager(ServiceSupport.currentUser().getRole())) {
            throw ApiException.forbidden("Only managers can view project membership.");
        }
        Project project = projectRepo.findById(projectId)
                .orElseThrow(() -> ApiException.notFound("Project not found: " + projectId));
        List<UserDto> members = membershipRepo.findByProject(project).stream()
                .map(m -> UserDto.from(m.getUser())).toList();
        List<MembershipRequestDto> requests = requestRepo.findByProjectOrderByCreatedAtDesc(project).stream()
                .map(MembershipRequestDto::from).toList();
        return new ProjectMembershipView(members, requests);
    }

    public record ProjectMembershipView(List<UserDto> members, List<MembershipRequestDto> requests) { }
}
