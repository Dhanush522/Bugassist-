package dev.bugassist.controller;

import dev.bugassist.domain.*;
import dev.bugassist.dto.UserDto;
import dev.bugassist.exception.ApiException;
import dev.bugassist.repository.BugRepository;
import dev.bugassist.repository.InviteCodeRepository;
import dev.bugassist.repository.ProjectMembershipRepository;
import dev.bugassist.repository.ProjectRepository;
import dev.bugassist.repository.UserRepository;
import dev.bugassist.service.MailService;
import dev.bugassist.service.ServiceSupport;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.security.SecureRandom;
import java.util.*;

// Essential 2 (role-based access): team + user management lives here - roles, block/remove,
// specialties. also Extra: company-ID onboarding (invite codes) and admin approval of new sign-ups.
// nearly everything here is gated behind requireManager() so only admins/PMs get in.
@RestController
@RequestMapping("/api/users")
public class UserController {

    private static final SecureRandom RNG = new SecureRandom();
    private static final List<BugStatus> CLOSED =
            List.of(BugStatus.RESOLVED, BugStatus.CLOSED, BugStatus.DUPLICATE);

    private final UserRepository userRepo;
    private final BugRepository bugRepo;
    private final InviteCodeRepository inviteRepo;
    private final ProjectRepository projectRepo;
    private final ProjectMembershipRepository membershipRepo;
    private final MailService mailService;

    public UserController(UserRepository userRepo, BugRepository bugRepo, InviteCodeRepository inviteRepo,
                          ProjectRepository projectRepo, ProjectMembershipRepository membershipRepo,
                          MailService mailService) {
        this.userRepo = userRepo;
        this.bugRepo = bugRepo;
        this.inviteRepo = inviteRepo;
        this.projectRepo = projectRepo;
        this.membershipRepo = membershipRepo;
        this.mailService = mailService;
    }

    // the full directory is management data - only ADMIN/PROJECT_MANAGER can pull it, so a
    // reporter can't just enumerate everyone's name/email/role
    @GetMapping("/developers")
    public List<UserDto> developers() {
        requireManager();
        return userRepo.findActiveByRole(Role.DEVELOPER).stream().map(UserDto::from).toList();
    }

    @GetMapping
    public List<UserDto> all() {
        requireManager();
        return userRepo.findAllActive().stream().map(UserDto::from).toList();
    }

    // Essential 2: manager-only - soft-delete a user (can't nuke your own account)
    // ---------- manager: remove (soft-delete) a user ----------
    @DeleteMapping("/{id}")
    @Transactional
    public void remove(@PathVariable String id) {
        User me = requireManager();
        if (me.getId().equals(id)) {
            throw ApiException.badRequest("You cannot remove your own account.");
        }
        User target = userRepo.findById(id)
                .orElseThrow(() -> ApiException.notFound("User not found."));
        ServiceSupport.guardManagedTarget(me, target);
        target.setDeleted(true);
        userRepo.save(target);
    }

    // Essential 2: manager-only - block/unblock (temporary, unlike remove)
    // ---------- manager: block / unblock a user (temporary) ----------
    @PutMapping("/{id}/block")
    @Transactional
    public UserDto block(@PathVariable String id) {
        return setBlocked(id, true);
    }

    @PutMapping("/{id}/unblock")
    @Transactional
    public UserDto unblock(@PathVariable String id) {
        return setBlocked(id, false);
    }

    private UserDto setBlocked(String id, boolean blocked) {
        User me = requireManager();
        if (me.getId().equals(id)) {
            throw ApiException.badRequest("You cannot block your own account.");
        }
        User target = userRepo.findById(id)
                .orElseThrow(() -> ApiException.notFound("User not found."));
        ServiceSupport.guardManagedTarget(me, target);
        target.setBlocked(blocked);
        // a manual unblock is a clean slate - wipe the gibberish strikes too, otherwise the
        // next bad report instantly re-blocks them
        if (!blocked) target.setGibberishStrikes(0);
        return UserDto.from(userRepo.save(target));
    }

    // Essential 2: the core role-based bit - a manager changes someone's role.
    // guards in here: only admins grant admin/PM, and you can't demote the last admin.
    // ---------- manager: set a user's role ----------
    public record RoleRequest(String role) { }

    @PutMapping("/{id}/role")
    @Transactional
    public UserDto setRole(@PathVariable String id, @RequestBody RoleRequest req) {
        User me = requireManager();
        User target = userRepo.findById(id)
                .orElseThrow(() -> ApiException.notFound("User not found."));
        ServiceSupport.guardManagedTarget(me, target);
        Role role = ServiceSupport.parseEnum(Role.class, req == null ? null : req.role());
        if (role == null) throw ApiException.badRequest("A role is required.");
        // Only ADMINs may promote anyone to ADMIN or PROJECT_MANAGER.
        if (me.getRole() != Role.ADMIN && (role == Role.ADMIN || role == Role.PROJECT_MANAGER)) {
            throw ApiException.forbidden("Only admins can grant admin or project-manager roles.");
        }
        // never let the last remaining admin be demoted - that would lock everyone out of
        // admin-only recovery (including whoever's doing it to themselves)
        if (target.getRole() == Role.ADMIN && role != Role.ADMIN
                && userRepo.findActiveByRole(Role.ADMIN).size() <= 1) {
            throw ApiException.badRequest("You cannot demote the last remaining admin.");
        }
        target.setRole(role);
        return UserDto.from(userRepo.save(target));
    }

    // ---------- manager: set a user's specialty ----------
    public record SpecialtyRequest(String specialty) { }

    @PutMapping("/{id}/specialty")
    @Transactional
    public UserDto setSpecialty(@PathVariable String id, @RequestBody SpecialtyRequest req) {
        User me = requireManager();
        User target = userRepo.findById(id)
                .orElseThrow(() -> ApiException.notFound("User not found."));
        ServiceSupport.guardManagedTarget(me, target);
        String specialty = req == null || req.specialty() == null ? null : req.specialty().trim();
        target.setSpecialty(specialty == null || specialty.isEmpty() ? null : specialty);
        return UserDto.from(userRepo.save(target));
    }

    // Essential 2: self-service - any logged-in user tweaks their own name/bio/experience
    // ---------- profile (self-service) ----------
    public record ProfileRequest(String name, String bio, String experience) { }

    @PutMapping("/me/profile")
    @Transactional
    public UserDto updateProfile(@RequestBody ProfileRequest req) {
        User me = ServiceSupport.currentUser();
        if (req.name() != null && !req.name().isBlank()) me.setName(req.name().trim());
        me.setBio(req.bio() == null ? null : req.bio().trim());
        me.setExperience(req.experience() == null ? null : req.experience().trim());
        return UserDto.from(userRepo.save(me));
    }

    public record SkillsRequest(List<String> skills) { }

    @PutMapping("/me/skills")
    @Transactional
    public UserDto updateSkills(@RequestBody SkillsRequest req) {
        User me = ServiceSupport.currentUser();
        if (me.getRole() != Role.DEVELOPER && me.getRole() != Role.TESTER) {
            throw ApiException.forbidden("Only developers and testers have skills.");
        }
        me.setSkills(new HashSet<>(req.skills() == null ? List.of() : req.skills()));
        return UserDto.from(userRepo.save(me));
    }

    // Essential 2: manager team view - who's on which project + who's floating (unassigned)
    // ---------- team view (membership-based: every project + all members + unassigned) ----------
    public record TeamMemberDto(String id, String name, String email, String role, String specialty,
                                String color, long openCount, boolean blocked) {
        static TeamMemberDto from(User u, long openCount) {
            return new TeamMemberDto(u.getId(), u.getName(), u.getEmail(), u.getRole().name(),
                    u.getSpecialty(), u.getColor(), openCount, u.isBlocked());
        }
    }
    public record TeamProjectDto(String projectId, String projectKey, String name,
                                 List<TeamMemberDto> members) { }
    public record TeamView(List<TeamProjectDto> projects, List<TeamMemberDto> unassigned) { }

    @GetMapping("/team")
    public TeamView team() {
        requireManager();

        List<TeamProjectDto> projects = new ArrayList<>();
        Set<String> assignedUserIds = new HashSet<>();

        for (Project project : projectRepo.findAll()) {
            List<TeamMemberDto> members = new ArrayList<>();
            for (ProjectMembership m : membershipRepo.findByProject(project)) {
                User u = m.getUser();
                if (u == null || u.isDeleted()) continue;
                assignedUserIds.add(u.getId());
                members.add(TeamMemberDto.from(u, openCount(u)));
            }
            members.sort(Comparator.comparing(TeamMemberDto::name, String.CASE_INSENSITIVE_ORDER));
            projects.add(new TeamProjectDto(project.getId(), project.getProjectKey(),
                    project.getName(), members));
        }
        projects.sort(Comparator.comparing(TeamProjectDto::projectKey, String.CASE_INSENSITIVE_ORDER));

        // Everyone active who isn't already listed under a project. We only hide ADMINs (org-wide
        // superusers, not really "team members"); PROJECT_MANAGERs DO show here so promoting
        // someone to PM doesn't make their card vanish from this page.
        List<TeamMemberDto> unassigned = new ArrayList<>();
        for (User u : userRepo.findAllActive()) {
            if (assignedUserIds.contains(u.getId())) continue;
            if (u.getRole() == Role.ADMIN) continue;
            unassigned.add(TeamMemberDto.from(u, openCount(u)));
        }
        unassigned.sort(Comparator.comparing(TeamMemberDto::name, String.CASE_INSENSITIVE_ORDER));

        return new TeamView(projects, unassigned);
    }

    private long openCount(User u) {
        return bugRepo.findByAssigneeOrderByCreatedAtDesc(u).stream()
                .filter(b -> !CLOSED.contains(b.getStatus())).count();
    }

    // Extra (company-ID onboarding): manager mints a single-use company ID for a dev/tester to sign up with
    // ---------- manager: company IDs (invite codes) ----------
    public record InviteRequest(String role, String specialty) { }
    public record InviteCodeDto(String id, String code, String role, String specialty,
                                boolean used, String usedByEmail) {
        static InviteCodeDto from(InviteCode c) {
            return new InviteCodeDto(c.getId(), c.getCode(), c.getRole().name(),
                    c.getSpecialty(), c.isUsed(), c.getUsedByEmail());
        }
    }

    @PostMapping("/invite-codes")
    @Transactional
    public InviteCodeDto createInvite(@RequestBody InviteRequest req) {
        requireManager();
        Role role;
        try { role = Role.valueOf(req.role().toUpperCase()); }
        catch (Exception e) { throw ApiException.badRequest("Role must be DEVELOPER or TESTER."); }
        if (role != Role.DEVELOPER && role != Role.TESTER) {
            throw ApiException.badRequest("Company IDs are only for developers and testers.");
        }
        String specialty = req.specialty() == null ? "" : req.specialty().trim();
        String prefix = role == Role.DEVELOPER ? "DEV" : "TST";
        String code = prefix + "-" + randomCode(6);
        return InviteCodeDto.from(inviteRepo.save(new InviteCode(code, role, specialty)));
    }

    @GetMapping("/invite-codes")
    public List<InviteCodeDto> listInvites() {
        requireManager();
        return inviteRepo.findAllByOrderByCreatedAtDesc().stream().map(InviteCodeDto::from).toList();
    }

    // Extra (admin-approval onboarding): review + approve people waiting to get in
    // ---------- new sign-ups awaiting approval ----------
    public record ApproveRequest(String role, String specialty) { }

    // admins AND project managers can see who's waiting (PMs are kept in the loop) ...
    @GetMapping("/pending")
    public List<UserDto> pending() {
        requireManager();
        return userRepo.findPending().stream().map(UserDto::from).toList();
    }

    // ... but only an ADMIN can actually approve someone and issue the company ID.
    @PostMapping("/pending/{id}/approve")
    @Transactional
    public InviteCodeDto approve(@PathVariable String id, @RequestBody ApproveRequest req) {
        User me = ServiceSupport.currentUser();
        if (me.getRole() != Role.ADMIN) {
            throw ApiException.forbidden("Only admins can approve new sign-ups and issue company IDs.");
        }
        User target = userRepo.findById(id)
                .orElseThrow(() -> ApiException.notFound("User not found."));
        if (target.isApproved()) {
            throw ApiException.badRequest(target.getName() + " is already active.");
        }
        Role role;
        try { role = Role.valueOf(req.role() == null ? "" : req.role().toUpperCase()); }
        catch (Exception e) { throw ApiException.badRequest("Pick a valid role for this user."); }
        if (role == Role.ADMIN) {
            throw ApiException.badRequest("New sign-ups can't be approved straight to admin.");
        }
        String specialty = req.specialty() == null ? "" : req.specialty().trim();
        String prefix = switch (role) {
            case DEVELOPER -> "DEV";
            case TESTER -> "TST";
            case PROJECT_MANAGER -> "PM";
            default -> "REP";
        };
        // single-use company ID, bound to this user's email so only they can redeem it
        InviteCode invite = new InviteCode(prefix + "-" + randomCode(6), role, specialty);
        invite.setTargetEmail(target.getEmail());
        inviteRepo.save(invite);

        String roleLabel = role.name().charAt(0) + role.name().substring(1).toLowerCase().replace('_', ' ');
        mailService.send(target.getEmail(), "You're approved on BugAssist — your company ID",
                "Hi " + target.getName() + ",\n\n"
                + "An admin has approved your BugAssist account as " + roleLabel + ".\n"
                + "Your company ID is: " + invite.getCode() + "\n\n"
                + "To activate: open the sign-in page, choose \"Finish sign-up\", enter your email and this "
                + "company ID, then the 6-digit code we email you.\n\n— BugAssist");
        return InviteCodeDto.from(invite);
    }

    // Essential 2: my little gatekeeper - every manager-only endpoint calls this first
    // throws if caller isn't ADMIN/PROJECT_MANAGER, otherwise returns them
    private User requireManager() {
        User me = ServiceSupport.currentUser();
        if (!ServiceSupport.isManager(me.getRole())) {
            throw ApiException.forbidden("Requires manager role.");
        }
        return me;
    }

    private static String randomCode(int n) {
        String alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < n; i++) sb.append(alphabet.charAt(RNG.nextInt(alphabet.length())));
        return sb.toString();
    }
}
