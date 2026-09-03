package dev.bugassist.service;

import dev.bugassist.domain.*;
import dev.bugassist.dto.MembershipRequestDto;
import dev.bugassist.exception.ApiException;
import dev.bugassist.repository.MembershipChangeRequestRepository;
import dev.bugassist.repository.ProjectMembershipRepository;
import dev.bugassist.repository.ProjectRepository;
import dev.bugassist.repository.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

// Tests for MembershipService access control - repos and mail are mocked, and the
// "current user" is set in SecurityContextHolder the same way JwtAuthFilter would, so the
// authorization branches actually get exercised.
class MembershipServiceTest {

    private ProjectRepository projectRepo;
    private UserRepository userRepo;
    private ProjectMembershipRepository membershipRepo;
    private MembershipChangeRequestRepository requestRepo;
    private MailService mailService;
    private NotificationService notificationService;
    private MembershipService service;

    private Project project;

    @BeforeEach
    void setUp() {
        projectRepo = mock(ProjectRepository.class);
        userRepo = mock(UserRepository.class);
        membershipRepo = mock(ProjectMembershipRepository.class);
        requestRepo = mock(MembershipChangeRequestRepository.class);
        mailService = mock(MailService.class);
        notificationService = mock(NotificationService.class);
        service = new MembershipService(projectRepo, userRepo, membershipRepo, requestRepo,
                mailService, notificationService);

        project = new Project("SHOP", "Shop", "the shop");
        project.setId("proj-1");
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private void authenticate(User user) {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, null, user.getAuthorities()));
    }

    private User user(String id, String name, Role role) {
        User u = new User(name, name.toLowerCase() + "@bugassist.dev", "hash", role);
        u.setId(id);
        return u;
    }

    // ---------- requestChange: authorization ----------

    @Test
    @DisplayName("requestChange is forbidden for a REPORTER (not a manager)")
    void requestChangeForbiddenForReporter() {
        authenticate(user("actor", "Rita", Role.REPORTER));
        ApiException ex = assertThrows(ApiException.class,
                () -> service.requestChange("proj-1", "target", MembershipAction.ADD));
        assertEquals(HttpStatus.FORBIDDEN, ex.getStatus());
        verifyNoInteractions(requestRepo);
    }

    @Test
    @DisplayName("requestChange is forbidden for a DEVELOPER (not a manager)")
    void requestChangeForbiddenForDeveloper() {
        authenticate(user("actor", "Dave", Role.DEVELOPER));
        ApiException ex = assertThrows(ApiException.class,
                () -> service.requestChange("proj-1", "target", MembershipAction.ADD));
        assertEquals(HttpStatus.FORBIDDEN, ex.getStatus());
    }

    @Test
    @DisplayName("requestChange rejects a null action with 400 (after passing the manager gate)")
    void requestChangeNullAction() {
        authenticate(user("actor", "Alice", Role.ADMIN));
        ApiException ex = assertThrows(ApiException.class,
                () -> service.requestChange("proj-1", "target", null));
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
    }

    @Test
    @DisplayName("a PROJECT_MANAGER cannot request changes against an ADMIN target (privilege guard)")
    void requestChangeGuardsAdminTarget() {
        authenticate(user("actor", "Paula", Role.PROJECT_MANAGER));
        User adminTarget = user("target", "Andy", Role.ADMIN);
        when(projectRepo.findById("proj-1")).thenReturn(Optional.of(project));
        when(userRepo.findById("target")).thenReturn(Optional.of(adminTarget));

        ApiException ex = assertThrows(ApiException.class,
                () -> service.requestChange("proj-1", "target", MembershipAction.ADD));
        assertEquals(HttpStatus.FORBIDDEN, ex.getStatus());
        verify(requestRepo, never()).save(any());
    }

    // ---------- requestChange: membership state validation ----------

    @Test
    @DisplayName("ADD is a conflict (409) when the target is already a member")
    void addAlreadyMemberConflicts() {
        authenticate(user("actor", "Alice", Role.ADMIN));
        User target = user("target", "Tom", Role.DEVELOPER);
        when(projectRepo.findById("proj-1")).thenReturn(Optional.of(project));
        when(userRepo.findById("target")).thenReturn(Optional.of(target));
        when(membershipRepo.existsByUserAndProject(target, project)).thenReturn(true);

        ApiException ex = assertThrows(ApiException.class,
                () -> service.requestChange("proj-1", "target", MembershipAction.ADD));
        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
    }

    @Test
    @DisplayName("REMOVE is a bad request (400) when the target is not a member")
    void removeNonMemberBadRequest() {
        authenticate(user("actor", "Alice", Role.ADMIN));
        User target = user("target", "Tom", Role.DEVELOPER);
        when(projectRepo.findById("proj-1")).thenReturn(Optional.of(project));
        when(userRepo.findById("target")).thenReturn(Optional.of(target));
        when(membershipRepo.existsByUserAndProject(target, project)).thenReturn(false);

        ApiException ex = assertThrows(ApiException.class,
                () -> service.requestChange("proj-1", "target", MembershipAction.REMOVE));
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
    }

    @Test
    @DisplayName("an identical still-pending request is a conflict (409)")
    void duplicatePendingConflicts() {
        authenticate(user("actor", "Alice", Role.ADMIN));
        User target = user("target", "Tom", Role.DEVELOPER);
        when(projectRepo.findById("proj-1")).thenReturn(Optional.of(project));
        when(userRepo.findById("target")).thenReturn(Optional.of(target));
        when(membershipRepo.existsByUserAndProject(target, project)).thenReturn(false);
        MembershipChangeRequest existing =
                new MembershipChangeRequest(target, project, MembershipAction.ADD, user("actor", "Alice", Role.ADMIN));
        when(requestRepo.findByTargetUserAndStatus(target, MembershipStatus.PENDING))
                .thenReturn(List.of(existing));

        ApiException ex = assertThrows(ApiException.class,
                () -> service.requestChange("proj-1", "target", MembershipAction.ADD));
        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
    }

    // ---------- requestChange: happy path ----------

    @Test
    @DisplayName("a valid ADD creates a PENDING request, emails the target, and does NOT change membership yet")
    void validAddCreatesPendingAndNotifies() {
        authenticate(user("actor", "Alice", Role.ADMIN));
        User target = user("target", "Tom", Role.DEVELOPER);
        when(projectRepo.findById("proj-1")).thenReturn(Optional.of(project));
        when(userRepo.findById("target")).thenReturn(Optional.of(target));
        when(membershipRepo.existsByUserAndProject(target, project)).thenReturn(false);
        when(requestRepo.findByTargetUserAndStatus(target, MembershipStatus.PENDING)).thenReturn(List.of());

        MembershipRequestDto dto = service.requestChange("proj-1", "target", MembershipAction.ADD);

        assertEquals("PENDING", dto.status());
        assertEquals("ADD", dto.action());
        verify(requestRepo).save(any(MembershipChangeRequest.class));
        verify(mailService).send(eq(target.getEmail()), anyString(), anyString());
        // The real membership table must not change until the user confirms.
        verify(membershipRepo, never()).save(any());
        verify(membershipRepo, never()).deleteByUserAndProject(any(), any());
    }

    // ---------- confirm / decline: authorization ----------

    private MembershipChangeRequest pendingRequest(User target, MembershipAction action) {
        MembershipChangeRequest req =
                new MembershipChangeRequest(target, project, action, user("actor", "Alice", Role.ADMIN));
        req.setId("req-1");
        return req;
    }

    @Test
    @DisplayName("confirm is forbidden for anyone other than the affected user")
    void confirmForbiddenForNonTarget() {
        User target = user("target", "Tom", Role.DEVELOPER);
        MembershipChangeRequest req = pendingRequest(target, MembershipAction.ADD);
        when(requestRepo.findById("req-1")).thenReturn(Optional.of(req));
        authenticate(user("intruder", "Ivy", Role.DEVELOPER)); // different id

        ApiException ex = assertThrows(ApiException.class, () -> service.confirm("req-1"));
        assertEquals(HttpStatus.FORBIDDEN, ex.getStatus());
        verify(membershipRepo, never()).save(any());
    }

    @Test
    @DisplayName("confirm is a bad request when the request is no longer PENDING")
    void confirmRejectsNonPending() {
        User target = user("target", "Tom", Role.DEVELOPER);
        MembershipChangeRequest req = pendingRequest(target, MembershipAction.ADD);
        req.setStatus(MembershipStatus.CONFIRMED);
        when(requestRepo.findById("req-1")).thenReturn(Optional.of(req));
        authenticate(target);

        ApiException ex = assertThrows(ApiException.class, () -> service.confirm("req-1"));
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
    }

    // ---------- confirm / decline: effects ----------

    @Test
    @DisplayName("confirm of an ADD grants membership and marks the request CONFIRMED")
    void confirmAddGrantsMembership() {
        User target = user("target", "Tom", Role.DEVELOPER);
        MembershipChangeRequest req = pendingRequest(target, MembershipAction.ADD);
        when(requestRepo.findById("req-1")).thenReturn(Optional.of(req));
        when(membershipRepo.existsByUserAndProject(target, project)).thenReturn(false);
        authenticate(target);

        MembershipRequestDto dto = service.confirm("req-1");

        assertEquals("CONFIRMED", dto.status());
        assertEquals(MembershipStatus.CONFIRMED, req.getStatus());
        assertNotNull(req.getResolvedAt());
        verify(membershipRepo).save(any(ProjectMembership.class));
    }

    @Test
    @DisplayName("confirm of a REMOVE revokes membership and marks the request CONFIRMED")
    void confirmRemoveRevokesMembership() {
        User target = user("target", "Tom", Role.DEVELOPER);
        MembershipChangeRequest req = pendingRequest(target, MembershipAction.REMOVE);
        when(requestRepo.findById("req-1")).thenReturn(Optional.of(req));
        when(membershipRepo.existsByUserAndProject(target, project)).thenReturn(true);
        authenticate(target);

        MembershipRequestDto dto = service.confirm("req-1");

        assertEquals("CONFIRMED", dto.status());
        verify(membershipRepo).deleteByUserAndProject(target, project);
        verify(membershipRepo, never()).save(any());
    }

    @Test
    @DisplayName("decline marks the request DECLINED without changing any membership")
    void declineLeavesMembershipUntouched() {
        User target = user("target", "Tom", Role.DEVELOPER);
        MembershipChangeRequest req = pendingRequest(target, MembershipAction.ADD);
        when(requestRepo.findById("req-1")).thenReturn(Optional.of(req));
        authenticate(target);

        MembershipRequestDto dto = service.decline("req-1");

        assertEquals("DECLINED", dto.status());
        assertEquals(MembershipStatus.DECLINED, req.getStatus());
        assertNotNull(req.getResolvedAt());
        verify(membershipRepo, never()).save(any());
        verify(membershipRepo, never()).deleteByUserAndProject(any(), any());
    }

    // ---------- reads ----------

    @Test
    @DisplayName("myRequests returns only the current user's own requests")
    void myRequestsScopedToCurrentUser() {
        User me = user("me", "Mia", Role.DEVELOPER);
        authenticate(me);
        MembershipChangeRequest req = pendingRequest(me, MembershipAction.ADD);
        when(requestRepo.findByTargetUserOrderByCreatedAtDesc(me)).thenReturn(List.of(req));

        List<MembershipRequestDto> mine = service.myRequests();

        assertEquals(1, mine.size());
        assertEquals("Mia", mine.get(0).targetUserName());
        verify(requestRepo).findByTargetUserOrderByCreatedAtDesc(me);
    }

    @Test
    @DisplayName("projectMembership is forbidden for a non-manager")
    void projectMembershipForbiddenForNonManager() {
        authenticate(user("me", "Rita", Role.REPORTER));
        ApiException ex = assertThrows(ApiException.class, () -> service.projectMembership("proj-1"));
        assertEquals(HttpStatus.FORBIDDEN, ex.getStatus());
    }
}
