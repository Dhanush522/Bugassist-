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

    /** creates the account, then fires off an email OTP */
    @PostMapping("/register")
    public AuthStep register(@Valid @RequestBody RegisterRequest req) {
        return authService.register(req);
    }

    // check the OTP from registration, hand back a JWT if it's right
    @PostMapping("/register/verify")
    public AuthStep verifyRegistration(@Valid @RequestBody VerifyRequest req) {
        return authService.verifyRegistration(req);
    }

    // password check first, then send the 2FA code
    @PostMapping("/login")
    public AuthStep login(@Valid @RequestBody LoginRequest req) {
        return authService.login(req);
    }

    /** verifies the 2FA code and logs the user in with a JWT */
    @PostMapping("/login/verify")
    public AuthStep verifyLogin(@Valid @RequestBody VerifyRequest req) {
        return authService.verifyLogin(req);
    }

    // resend the code, works for either email verification or 2FA
    @PostMapping("/resend")
    public AuthStep resend(@Valid @RequestBody ResendRequest req) {
        return authService.resend(req);
    }

    // kicks off password reset - emails a one-time code
    @PostMapping("/forgot-password")
    public AuthStep forgotPassword(@Valid @RequestBody ForgotPasswordRequest req) {
        return authService.forgotPassword(req);
    }

    /** checks the reset code and sets the new password */
    @PostMapping("/reset-password")
    public AuthStep resetPassword(@Valid @RequestBody ResetPasswordRequest req) {
        return authService.resetPassword(req);
    }

    @GetMapping("/me")
    public UserDto me() {
        return UserDto.from(ServiceSupport.currentUser());
    }
}
