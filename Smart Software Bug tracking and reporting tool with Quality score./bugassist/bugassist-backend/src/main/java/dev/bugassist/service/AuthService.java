package dev.bugassist.service;

import dev.bugassist.domain.InviteCode;
import dev.bugassist.domain.OtpPurpose;
import dev.bugassist.domain.Role;
import dev.bugassist.domain.User;
import dev.bugassist.dto.AuthDtos.*;
import dev.bugassist.dto.UserDto;
import dev.bugassist.exception.ApiException;
import dev.bugassist.repository.InviteCodeRepository;
import dev.bugassist.repository.UserRepository;
import dev.bugassist.security.JwtService;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// registration needs an email OTP before the account's active; login checks the
// password then asks for a 2FA email OTP. Falls back to a console code when SMTP's
// not set up. 2FA can be switched off via bugassist.auth.otp-enabled=false.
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

    // ---- registration ----
    public AuthStep register(RegisterRequest req) {
        if (userRepo.existsByEmailIgnoreCase(req.email())) {
            throw ApiException.conflict("An account with that email already exists.");
        }
        // public sign-ups are ALWAYS reporters - any role the client tries to send is ignored.
        // Getting a developer/tester account only happens later via a valid company/invite code.
        User user = new User(req.name().trim(), req.email().trim().toLowerCase(),
                passwordEncoder.encode(req.password()), Role.REPORTER);
        user.setColor(PALETTE[(int) (userRepo.count() % PALETTE.length)]);
        user.setEmailVerified(false);
        userRepo.save(user);

        var ch = otpService.issue(user.getEmail(), OtpPurpose.VERIFY_EMAIL);
        return AuthStep.otpSent(user.getEmail(), OtpPurpose.VERIFY_EMAIL.name(),
                "We sent a 6-digit code to " + user.getEmail() + " to verify your account.", ch.devCode());
    }

    @Transactional
    public AuthStep verifyRegistration(VerifyRequest req) {
        otpService.verify(req.email(), OtpPurpose.VERIFY_EMAIL, req.code());
        User user = userRepo.findByEmailIgnoreCase(req.email().trim())
                .orElseThrow(() -> ApiException.notFound("User not found"));
        ensureActive(user);
        user.setEmailVerified(true);

        // a company ID (if given) bumps the user up to developer/tester
        String companyId = req.companyId() == null ? "" : req.companyId().trim();
        if (!companyId.isEmpty()) {
            InviteCode code = inviteRepo.findByCodeAndUsedFalse(companyId)
                    .orElseThrow(() -> ApiException.badRequest("That company ID is invalid or already used."));
            // claim it atomically - if a concurrent signup grabbed it first, claimed==0 and we bail,
            // so a single-use code can never upgrade two accounts
            if (inviteRepo.claim(companyId, user.getEmail()) == 0) {
                throw ApiException.badRequest("That company ID is invalid or already used.");
            }
            user.setRole(code.getRole());
            user.setSpecialty(code.getSpecialty());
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

        // gotta verify email before anything else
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
        // recheck in case they were blocked/removed between the password step and now
        ensureActive(user);
        return AuthStep.authenticated(jwtService.generateToken(user), UserDto.from(user));
    }

    // ---- forgot / reset password ----
    public AuthStep forgotPassword(ForgotPasswordRequest req) {
        String email = req.email().trim().toLowerCase();
        String message = "If an account exists for " + req.email()
                + ", we've sent a 6-digit password-reset code to it.";
        // same response either way so we don't leak whether the email exists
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
        // a blocked/removed account can't reset-then-sign-in
        ensureActive(user);
        user.setPassword(passwordEncoder.encode(req.newPassword()));
        user.setEmailVerified(true); // they proved they own the email, so mark it verified too
        userRepo.save(user);
        // just log them straight in after a successful reset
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
        // don't reveal whether the account exists - same response either way, and only
        // actually send a code when there really is an account behind the email
        if (!userRepo.existsByEmailIgnoreCase(req.email())) {
            return AuthStep.otpSent(req.email(), purpose.name(),
                    "A new code has been sent to " + req.email() + ".", null);
        }
        var ch = otpService.issue(req.email().trim().toLowerCase(), purpose);
        return AuthStep.otpSent(req.email(), purpose.name(),
                "A new code has been sent to " + req.email() + ".", ch.devCode());
    }

    // block a fresh token going to an account blocked/removed in the meantime - login() runs
    // through the auth manager which already checks this, so this covers the OTP/reset paths
    private void ensureActive(User user) {
        if (user.isDeleted()) throw ApiException.forbidden("This account no longer exists.");
        if (user.isBlocked()) {
            throw ApiException.forbidden("This account has been blocked. Please contact an administrator.");
        }
    }
}
