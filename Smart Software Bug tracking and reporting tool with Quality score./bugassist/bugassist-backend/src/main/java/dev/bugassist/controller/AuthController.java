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

    /** Step 1 of registration — creates the account and sends an email OTP. */
    @PostMapping("/register")
    public AuthStep register(@Valid @RequestBody RegisterRequest req) {
        return authService.register(req);
    }

    /** Step 2 of registration — verify the email OTP, returns a JWT. */
    @PostMapping("/register/verify")
    public AuthStep verifyRegistration(@Valid @RequestBody VerifyRequest req) {
        return authService.verifyRegistration(req);
    }

    /** Step 1 of login — checks the password, then sends a 2FA OTP. */
    @PostMapping("/login")
    public AuthStep login(@Valid @RequestBody LoginRequest req) {
        return authService.login(req);
    }

    /** Step 2 of login — verify the 2FA OTP, returns a JWT. */
    @PostMapping("/login/verify")
    public AuthStep verifyLogin(@Valid @RequestBody VerifyRequest req) {
        return authService.verifyLogin(req);
    }

    /** Request a fresh code (email verification or 2FA). */
    @PostMapping("/resend")
    public AuthStep resend(@Valid @RequestBody ResendRequest req) {
        return authService.resend(req);
    }

    /** Step 1 of a password reset — emails a one-time code. */
    @PostMapping("/forgot-password")
    public AuthStep forgotPassword(@Valid @RequestBody ForgotPasswordRequest req) {
        return authService.forgotPassword(req);
    }

    /** Step 2 of a password reset — verify the code and set a new password. */
    @PostMapping("/reset-password")
    public AuthStep resetPassword(@Valid @RequestBody ResetPasswordRequest req) {
        return authService.resetPassword(req);
    }

    @GetMapping("/me")
    public UserDto me() {
        return UserDto.from(ServiceSupport.currentUser());
    }
}
