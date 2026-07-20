package dev.bugassist.service;

import dev.bugassist.domain.Role;
import dev.bugassist.domain.User;
import dev.bugassist.dto.AuthDtos.*;
import dev.bugassist.dto.UserDto;
import dev.bugassist.exception.ApiException;
import dev.bugassist.repository.UserRepository;
import dev.bugassist.security.JwtService;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

/**
 * Registration and login (essential req #1). Passwords are BCrypt-hashed and a
 * stateless JWT is issued on success.
 */
@Service
public class AuthService {

    private static final String[] PALETTE =
        {"#4a5fd0", "#2f8f83", "#6d5ef0", "#3b6fd4", "#2c9c6a", "#c07d1a"};

    private final UserRepository userRepo;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final AuthenticationManager authManager;

    public AuthService(UserRepository userRepo, PasswordEncoder passwordEncoder,
                       JwtService jwtService, AuthenticationManager authManager) {
        this.userRepo = userRepo;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.authManager = authManager;
    }

    public AuthResponse register(RegisterRequest req) {
        if (userRepo.existsByEmailIgnoreCase(req.email())) {
            throw ApiException.conflict("An account with that email already exists.");
        }
        Role role = req.role() == null ? Role.REPORTER : req.role();
        User user = new User(req.name().trim(), req.email().trim().toLowerCase(),
                passwordEncoder.encode(req.password()), role);
        user.setColor(PALETTE[(int) (userRepo.count() % PALETTE.length)]);
        userRepo.save(user);
        return new AuthResponse(jwtService.generateToken(user), UserDto.from(user));
    }

    public AuthResponse login(LoginRequest req) {
        authManager.authenticate(
                new UsernamePasswordAuthenticationToken(req.email().trim().toLowerCase(), req.password()));
        User user = userRepo.findByEmailIgnoreCase(req.email().trim())
                .orElseThrow(() -> ApiException.notFound("User not found"));
        return new AuthResponse(jwtService.generateToken(user), UserDto.from(user));
    }
}
