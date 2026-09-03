package dev.bugassist.controller;

import dev.bugassist.dto.AuthDtos.*;
import dev.bugassist.dto.UserDto;
import dev.bugassist.service.AuthService;
import dev.bugassist.service.ServiceSupport;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

// Essential 1: all my login/registration endpoints hang off here. also the Extra stuff -
// OTP verify, 2FA, finish sign-up, forgot/reset password, Google. thin layer, real work's in AuthService.
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;
    public AuthController(AuthService authService) { this.authService = authService; }

    // Essential 1 + Extra (admin-approval onboarding): creates the account, then fires off an email OTP
    @PostMapping("/register")
    public AuthStep register(@Valid @RequestBody RegisterRequest req) {
        return authService.register(req);
    }

    // check the OTP from registration, hand back a JWT if it's right
    @PostMapping("/register/verify")
    public AuthStep verifyRegistration(@Valid @RequestBody VerifyRequest req) {
        return authService.verifyRegistration(req);
    }

    // Essential 1 (login): password check first, then send the 2FA code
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

    // Extra (company-ID onboarding): a pending user submits their emailed company ID, we send the email code
    @PostMapping("/finish")
    public AuthStep finish(@Valid @RequestBody FinishRequest req) {
        return authService.finishStart(req);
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

    // Extra (Google sign-in): exchanges a Google Sign-In ID token for a BugAssist JWT
    public record GoogleRequest(String idToken) { }

    @PostMapping("/google")
    public AuthStep google(@RequestBody GoogleRequest req) {
        return authService.googleSignIn(req == null ? null : req.idToken());
    }

    // Essential 1: who am I? front-end calls this on load to rehydrate the logged-in user from the JWT
    @GetMapping("/me")
    public UserDto me() {
        return UserDto.from(ServiceSupport.currentUser());
    }
}
