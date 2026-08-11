package dev.bugassist.controller;

import dev.bugassist.domain.InviteCode;
import dev.bugassist.domain.Role;
import dev.bugassist.domain.User;
import dev.bugassist.dto.UserDto;
import dev.bugassist.exception.ApiException;
import dev.bugassist.repository.InviteCodeRepository;
import dev.bugassist.repository.UserRepository;
import dev.bugassist.service.ServiceSupport;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.security.SecureRandom;
import java.util.List;

@RestController
@RequestMapping("/api/users")
public class UserController {

    private static final SecureRandom RNG = new SecureRandom();

    private final UserRepository userRepo;
    private final InviteCodeRepository inviteRepo;

    public UserController(UserRepository userRepo, InviteCodeRepository inviteRepo) {
        this.userRepo = userRepo;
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

    // ---- admin assigns roles (roles are NOT chosen at signup) ----
    public record RoleRequest(String role) { }

    @PutMapping("/{id}/role")
    @Transactional
    public UserDto setRole(@PathVariable String id, @RequestBody RoleRequest req) {
        if (ServiceSupport.currentUser().getRole() != Role.ADMIN) {
            throw ApiException.forbidden("Only an admin can assign roles.");
        }
        Role role;
        try {
            role = Role.valueOf(req.role().toUpperCase());
        } catch (Exception e) {
            throw ApiException.badRequest("Role must be one of REPORTER, DEVELOPER, ADMIN.");
        }
        User target = userRepo.findById(id)
                .orElseThrow(() -> ApiException.notFound("User not found."));
        target.setRole(role);
        return UserDto.from(userRepo.save(target));
    }

    // ---- self-service profile ----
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

    public record SkillsRequest(java.util.List<String> skills) { }

    @PutMapping("/me/skills")
    @Transactional
    public UserDto updateSkills(@RequestBody SkillsRequest req) {
        User me = ServiceSupport.currentUser();
        if (me.getRole() != Role.DEVELOPER) {
            throw ApiException.forbidden("Only developers maintain skill areas.");
        }
        me.setSkills(new java.util.HashSet<>(req.skills() == null ? java.util.List.of() : req.skills()));
        return UserDto.from(userRepo.save(me));
    }

    // ---- admin: company IDs (invite codes) ----
    // A company ID always grants DEVELOPER in this build (no TESTER role, no specialty).
    public record InviteCodeDto(String id, String code, String role,
                                boolean used, String usedByEmail) {
        static InviteCodeDto from(InviteCode c) {
            return new InviteCodeDto(c.getId(), c.getCode(), c.getRole().name(),
                    c.isUsed(), c.getUsedByEmail());
        }
    }

    @PostMapping("/invite-codes")
    @Transactional
    public InviteCodeDto createInvite() {
        requireAdmin();
        String code = "DEV-" + randomCode(6);
        return InviteCodeDto.from(inviteRepo.save(new InviteCode(code, Role.DEVELOPER)));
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
