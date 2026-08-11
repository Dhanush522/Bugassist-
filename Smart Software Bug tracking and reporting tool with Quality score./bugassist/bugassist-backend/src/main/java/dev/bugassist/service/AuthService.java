package dev.bugassist.service;

import dev.bugassist.domain.OtpPurpose;
import dev.bugassist.domain.Role;
import dev.bugassist.domain.User;
import dev.bugassist.dto.AuthDtos.*;
import dev.bugassist.dto.UserDto;
import dev.bugassist.domain.InviteCode;
import dev.bugassist.exception.ApiException;
import dev.bugassist.repository.InviteCodeRepository;
import dev.bugassist.repository.UserRepository;
import dev.bugassist.security.JwtService;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

/**
 * Authentication with real-world flows:
 *  - registration issues an email-verification OTP before the account is usable;
 *  - login verifies the password, then requires a second-factor email OTP (2FA);
 *  - a forgotten password is reset with an emailed OTP.
 * Every code is emailed when SMTP is configured, and otherwise returned as a dev
 * code so the flow always works. 2FA can be turned off with bugassist.auth.otp-enabled=false.
 */
@Service
public class AuthService {

    private static final String[] PALETTE =
        {"#4a5fd0", "#2f8f83", "#6d5ef0", "#3b6fd4", "#2c9c6a", "#c07d1a"};

    private final UserRepository userRepo;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final AuthenticationManager authManager;
    private final OtpService otpService;
    private final InviteCodeRepository inviteRepo;

    public AuthService(UserRepository userRepo, PasswordEncoder passwordEncoder,
                       JwtService jwtService, AuthenticationManager authManager,
                       OtpService otpService, InviteCodeRepository inviteRepo) {
        this.userRepo = userRepo;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.authManager = authManager;
        this.otpService = otpService;
        this.inviteRepo = inviteRepo;
    }

    // ---- registration (create account, then verify email by OTP) ----
    public AuthStep register(RegisterRequest req) {
        if (userRepo.existsByEmailIgnoreCase(req.email())) {
            throw ApiException.conflict("An account with that email already exists.");
        }
        // Roles are NEVER chosen at signup — every new account is a REPORTER regardless of
        // what the request contains. Developer/admin roles are assigned later by an admin.
        User user = new User(req.name().trim(), req.email().trim().toLowerCase(),
                passwordEncoder.encode(req.password()), Role.REPORTER);
        user.setColor(PALETTE[(int) (userRepo.count() % PALETTE.length)]);
        user.setEmailVerified(false);
        userRepo.save(user);

        var ch = otpService.issue(user.getEmail(), OtpPurpose.VERIFY_EMAIL);
        return AuthStep.otpSent(user.getEmail(), OtpPurpose.VERIFY_EMAIL.name(),
                "We sent a 6-digit code to " + user.getEmail() + " to verify your account.", ch.devCode());
    }

    public AuthStep verifyRegistration(VerifyRequest req) {
        otpService.verify(req.email(), OtpPurpose.VERIFY_EMAIL, req.code());
        User user = userRepo.findByEmailIgnoreCase(req.email().trim())
                .orElseThrow(() -> ApiException.notFound("User not found"));
        user.setEmailVerified(true);

        // Optional company ID: a valid, unused code upgrades the new account to its
        // role (always DEVELOPER in this build). This is an additional onboarding path.
        String companyId = req.companyId() == null ? "" : req.companyId().trim();
        if (!companyId.isBlank()) {
            InviteCode invite = inviteRepo.findByCodeAndUsedFalse(companyId)
                    .orElseThrow(() -> ApiException.badRequest("That company ID is invalid or already used."));
            user.setRole(invite.getRole());
            invite.setUsed(true);
            invite.setUsedByEmail(user.getEmail());
            inviteRepo.save(invite);
        }

        userRepo.save(user);
        return AuthStep.authenticated(jwtService.generateToken(user), UserDto.from(user));
    }

    // ---- login (password, then 2FA) ----
    public AuthStep login(LoginRequest req) {
        authManager.authenticate(
                new UsernamePasswordAuthenticationToken(req.email().trim().toLowerCase(), req.password()));
        User user = userRepo.findByEmailIgnoreCase(req.email().trim())
                .orElseThrow(() -> ApiException.notFound("User not found"));

        // Unverified accounts must verify their email first.
        if (!user.isEmailVerified()) {
            var ch = otpService.issue(user.getEmail(), OtpPurpose.VERIFY_EMAIL);
            return AuthStep.otpSent(user.getEmail(), OtpPurpose.VERIFY_EMAIL.name(),
                    "Please verify your email first — we sent a code to " + user.getEmail() + ".", ch.devCode());
        }

        if (otpService.isEnabled()) {
            var ch = otpService.issue(user.getEmail(), OtpPurpose.LOGIN_2FA);
            return AuthStep.otpSent(user.getEmail(), OtpPurpose.LOGIN_2FA.name(),
                    "We sent a 6-digit sign-in code to " + user.getEmail() + ".", ch.devCode());
        }
        return AuthStep.authenticated(jwtService.generateToken(user), UserDto.from(user));
    }

    public AuthStep verifyLogin(VerifyRequest req) {
        otpService.verify(req.email(), OtpPurpose.LOGIN_2FA, req.code());
        User user = userRepo.findByEmailIgnoreCase(req.email().trim())
                .orElseThrow(() -> ApiException.notFound("User not found"));
        return AuthStep.authenticated(jwtService.generateToken(user), UserDto.from(user));
    }

    // ---- resend a code ----
    public AuthStep resend(ResendRequest req) {
        OtpPurpose purpose;
        try {
            purpose = OtpPurpose.valueOf(req.purpose());
        } catch (Exception e) {
            throw ApiException.badRequest("Unknown code purpose.");
        }
        if (!userRepo.existsByEmailIgnoreCase(req.email())) {
            throw ApiException.notFound("No account with that email.");
        }
        var ch = otpService.issue(req.email().trim().toLowerCase(), purpose);
        return AuthStep.otpSent(req.email(), purpose.name(),
                "A new code has been sent to " + req.email() + ".", ch.devCode());
    }

    // ---- forgot / reset password ----
    public AuthStep forgotPassword(ForgotPasswordRequest req) {
        String email = req.email().trim().toLowerCase();
        String message = "If an account exists for " + req.email()
                + ", we've sent a 6-digit password-reset code to it.";
        // Only issue a code when the account exists, but never disclose which —
        // the response is identical either way to avoid email enumeration.
        if (!userRepo.existsByEmailIgnoreCase(email)) {
            return AuthStep.otpSent(req.email(), OtpPurpose.RESET_PASSWORD.name(), message, null);
        }
        var ch = otpService.issue(email, OtpPurpose.RESET_PASSWORD);
        return AuthStep.otpSent(req.email(), OtpPurpose.RESET_PASSWORD.name(), message, ch.devCode());
    }

    public AuthStep resetPassword(ResetPasswordRequest req) {
        otpService.verify(req.email(), OtpPurpose.RESET_PASSWORD, req.code());
        User user = userRepo.findByEmailIgnoreCase(req.email().trim())
                .orElseThrow(() -> ApiException.notFound("User not found"));
        user.setPassword(passwordEncoder.encode(req.newPassword()));
        user.setEmailVerified(true); // proving email ownership also verifies it
        userRepo.save(user);
        return AuthStep.authenticated(jwtService.generateToken(user), UserDto.from(user));
    }
}
