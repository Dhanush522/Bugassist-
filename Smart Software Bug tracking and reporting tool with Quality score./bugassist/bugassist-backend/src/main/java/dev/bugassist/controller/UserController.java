package dev.bugassist.controller;

import dev.bugassist.domain.*;
import dev.bugassist.dto.UserDto;
import dev.bugassist.exception.ApiException;
import dev.bugassist.repository.BugRepository;
import dev.bugassist.repository.InviteCodeRepository;
import dev.bugassist.repository.UserRepository;
import dev.bugassist.service.ServiceSupport;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.security.SecureRandom;
import java.util.*;

@RestController
@RequestMapping("/api/users")
public class UserController {

    private static final SecureRandom RNG = new SecureRandom();
    private static final List<BugStatus> CLOSED =
            List.of(BugStatus.RESOLVED, BugStatus.CLOSED, BugStatus.DUPLICATE);

    private final UserRepository userRepo;
    private final BugRepository bugRepo;
    private final InviteCodeRepository inviteRepo;

    public UserController(UserRepository userRepo, BugRepository bugRepo, InviteCodeRepository inviteRepo) {
        this.userRepo = userRepo;
        this.bugRepo = bugRepo;
        this.inviteRepo = inviteRepo;
    }

    @GetMapping("/developers")
    public List<UserDto> developers() {
        return userRepo.findByRole(Role.DEVELOPER).stream().map(UserDto::from).toList();
    }

    @GetMapping
    public List<UserDto> all() {
        return userRepo.findAll().stream().map(UserDto::from).toList();
    }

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

    // ---------- team view (grouped by current project) ----------
    public record TeamMemberDto(String id, String name, String email, String role, String specialty,
                                String color, List<String> projects, long openCount, boolean free) { }

    @GetMapping("/team")
    public List<TeamMemberDto> team() {
        List<User> members = new ArrayList<>();
        members.addAll(userRepo.findByRole(Role.DEVELOPER));
        members.addAll(userRepo.findByRole(Role.TESTER));
        List<TeamMemberDto> out = new ArrayList<>();
        for (User u : members) {
            List<Bug> open = bugRepo.findByAssigneeOrderByCreatedAtDesc(u).stream()
                    .filter(b -> !CLOSED.contains(b.getStatus())).toList();
            List<String> projects = open.stream()
                    .map(b -> b.getProject().getProjectKey()).distinct().sorted().toList();
            out.add(new TeamMemberDto(u.getId(), u.getName(), u.getEmail(), u.getRole().name(),
                    u.getSpecialty(), u.getColor(), projects, open.size(), open.isEmpty()));
        }
        return out;
    }

    // ---------- admin: company IDs (invite codes) ----------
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
        requireAdmin();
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
        requireAdmin();
        return inviteRepo.findAllByOrderByCreatedAtDesc().stream().map(InviteCodeDto::from).toList();
    }

    private void requireAdmin() {
        if (ServiceSupport.currentUser().getRole() != Role.ADMIN) {
            throw ApiException.forbidden("Requires admin role.");
        }
    }

    private static String randomCode(int n) {
        String alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < n; i++) sb.append(alphabet.charAt(RNG.nextInt(alphabet.length())));
        return sb.toString();
    }
}
