package dev.bugassist.controller;

import dev.bugassist.domain.Role;
import dev.bugassist.domain.User;
import dev.bugassist.dto.UserDto;
import dev.bugassist.exception.ApiException;
import dev.bugassist.repository.UserRepository;
import dev.bugassist.service.ServiceSupport;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/users")
public class UserController {

    private final UserRepository userRepo;
    public UserController(UserRepository userRepo) { this.userRepo = userRepo; }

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
}
