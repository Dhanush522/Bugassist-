package dev.bugassist.controller;

import dev.bugassist.domain.Role;
import dev.bugassist.dto.UserDto;
import dev.bugassist.repository.UserRepository;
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
}
