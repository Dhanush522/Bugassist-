package dev.bugassist.controller;

import dev.bugassist.dto.AuthDtos.*;
import dev.bugassist.dto.UserDto;
import dev.bugassist.service.AuthService;
import dev.bugassist.service.ServiceSupport;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;
    public AuthController(AuthService authService) { this.authService = authService; }

    @PostMapping("/register")
    public AuthResponse register(@Valid @RequestBody RegisterRequest req) {
        return authService.register(req);
    }

    @PostMapping("/login")
    public AuthResponse login(@Valid @RequestBody LoginRequest req) {
        return authService.login(req);
    }

    @GetMapping("/me")
    public UserDto me() {
        return UserDto.from(ServiceSupport.currentUser());
    }
}
