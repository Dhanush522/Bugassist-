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

// Essential 1: this is the heart of my login & registration. Also Extra: OTP email
// verification + login 2FA, admin-approval onboarding, Google sign-in, password reset.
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
    private final GoogleAuthService googleAuthService;
    private final NotificationService notificationService;

    public AuthService(UserRepository userRepo, PasswordEncoder passwordEncoder,
                       JwtService jwtService, AuthenticationManager authManager,
                       OtpService otpService, InviteCodeRepository inviteRepo,
                       GoogleAuthService googleAuthService,
                       NotificationService notificationService) {
        this.userRepo = userRepo;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.authManager = authManager;
        this.otpService = otpService;
        this.inviteRepo = inviteRepo;
        this.googleAuthService = googleAuthService;
        this.notificationService = notificationService;
    }

    // ---- registration ----
    // Essential 1 (registration) + Extra: admin-approval onboarding.
    // A new sign-up doesn't get in on its own: the account is created PENDING and admins + PMs
    // are notified. An admin then assigns a role and emails a company ID; the user finishes with
    // that company ID + an email code (see finishStart / verifyRegistration).
    public AuthStep register(RegisterRequest req) {
        if (userRepo.existsByEmailIgnoreCase(req.email())) {
            throw ApiException.conflict("An account with that email already exists.");
        }
        User user = new User(req.name().trim(), req.email().trim().toLowerCase(),
                passwordEncoder.encode(req.password()), Role.REPORTER);
        user.setColor(PALETTE[(int) (userRepo.count() % PALETTE.length)]);
        user.setEmailVerified(false);
        user.setApproved(false);   // waiting for an admin
        userRepo.save(user);

        // admins act on this; project managers are informed too but can't issue the company ID
        notificationService.notifyManagers(
                "New sign-up awaiting approval: " + user.getName() + " (" + user.getEmail() + ")", "/team");

        return AuthStep.pendingApproval(user.getEmail(),
                "Thanks for registering! An admin will review your account and email you a company ID. "
                + "Once you have it, choose \"Finish sign-up\" to activate your account.");
    }

    // ---- finish sign-up: pending user starts with their emailed company ID ----
    // Extra: company-ID onboarding / admin approval.
    // validates the company ID, then sends the email verification code they'll submit next.
    public AuthStep finishStart(FinishRequest req) {
        String email = req.email().trim().toLowerCase();
        User user = userRepo.findByEmailIgnoreCase(email)
                .orElseThrow(() -> ApiException.badRequest("No account with that email. Please register first."));
        ensureActive(user);
        if (user.isApproved()) {
            throw ApiException.badRequest("This account is already active — just sign in.");
        }
        String companyId = req.companyId() == null ? "" : req.companyId().trim();
        InviteCode code = inviteRepo.findByCodeAndUsedFalse(companyId)
                .orElseThrow(() -> ApiException.badRequest("That company ID is invalid or already used."));
        if (code.getTargetEmail() != null && !code.getTargetEmail().equalsIgnoreCase(email)) {
            throw ApiException.badRequest("That company ID was issued for a different account.");
        }
        var ch = otpService.issue(email, OtpPurpose.VERIFY_EMAIL);
        return AuthStep.otpSent(email, OtpPurpose.VERIFY_EMAIL.name(),
                "We sent a 6-digit code to " + email + " to finish activating your account.", ch.devCode());
    }

    // Extra: OTP email verification - checks the emailed code, redeems the company ID,
    // and only then flips the account to active with its real role.
    @Transactional
    public AuthStep verifyRegistration(VerifyRequest req) {
        otpService.verify(req.email(), OtpPurpose.VERIFY_EMAIL, req.code());
        User user = userRepo.findByEmailIgnoreCase(req.email().trim())
                .orElseThrow(() -> ApiException.notFound("User not found"));
        ensureActive(user);
        user.setEmailVerified(true);

        // a pending sign-up MUST redeem the company ID an admin emailed them - that's what
        // sets their role and flips the account to approved/active
        String companyId = req.companyId() == null ? "" : req.companyId().trim();
        if (!user.isApproved() && companyId.isEmpty()) {
            throw ApiException.badRequest("A company ID is required to finish signing up. "
                    + "Check the email your admin sent you.");
        }
        if (!companyId.isEmpty()) {
            InviteCode code = inviteRepo.findByCodeAndUsedFalse(companyId)
                    .orElseThrow(() -> ApiException.badRequest("That company ID is invalid or already used."));
            if (code.getTargetEmail() != null && !code.getTargetEmail().equalsIgnoreCase(user.getEmail())) {
                throw ApiException.badRequest("That company ID was issued for a different account.");
            }
            // claim it atomically - if a concurrent signup grabbed it first, claimed==0 and we bail,
            // so a single-use code can never activate two accounts
            if (inviteRepo.claim(companyId, user.getEmail()) == 0) {
                throw ApiException.badRequest("That company ID is invalid or already used.");
            }
            user.setRole(code.getRole());
            user.setSpecialty(code.getSpecialty());
            user.setApproved(true);   // company ID redeemed => account is now active
        }
        userRepo.save(user);
        return AuthStep.authenticated(jwtService.generateToken(user), UserDto.from(user));
    }

    // ---- Google sign-in ----
    // Extra: Google sign-in.
    // verifies the Google ID token, then signs in an existing user or creates a fresh
    // REPORTER account for that Google email. No password step / no 2FA - Google already
    // proved they own the email.
    public AuthStep googleSignIn(String idToken) {
        GoogleAuthService.GoogleUser g = googleAuthService.verify(idToken);
        User user = userRepo.findByEmailIgnoreCase(g.email()).orElse(null);
        if (user == null) {
            user = new User(g.name(), g.email(),
                    passwordEncoder.encode(java.util.UUID.randomUUID().toString()), Role.REPORTER);
            user.setColor(PALETTE[(int) (userRepo.count() % PALETTE.length)]);
            user.setEmailVerified(true);
            user.setApproved(true);   // Google already verified them - no admin approval needed
            userRepo.save(user);
        } else {
            ensureActive(user);
            if (!user.isEmailVerified()) {
                user.setEmailVerified(true);
                userRepo.save(user);
            }
        }
        return AuthStep.authenticated(jwtService.generateToken(user), UserDto.from(user));
    }

    // ---- login (password, then 2FA) ----
    // Essential 1 (login) + Extra: login 2FA. check the password first, then if 2FA's on
    // I fire off an email code instead of handing back a token straight away.
    public AuthStep login(LoginRequest req) {
        authManager.authenticate(
                new UsernamePasswordAuthenticationToken(req.email().trim().toLowerCase(), req.password()));
        User user = userRepo.findByEmailIgnoreCase(req.email().trim())
                .orElseThrow(() -> ApiException.notFound("User not found"));

        // a pending sign-up can't log in the normal way - they activate via the company ID flow
        if (!user.isApproved()) {
            throw ApiException.forbidden("Your account is awaiting admin approval. You'll get a company "
                    + "ID by email — use \"Finish sign-up\" once it arrives.");
        }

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

    // Extra: login 2FA - second step. code checks out => here's your token.
    public AuthStep verifyLogin(VerifyRequest req) {
        otpService.verify(req.email(), OtpPurpose.LOGIN_2FA, req.code());
        User user = userRepo.findByEmailIgnoreCase(req.email().trim())
                .orElseThrow(() -> ApiException.notFound("User not found"));
        // recheck in case they were blocked/removed between the password step and now
        ensureActive(user);
        return AuthStep.authenticated(jwtService.generateToken(user), UserDto.from(user));
    }

    // ---- forgot / reset password ----
    // Extra: password reset. email a reset code, but stay vague about whether the account exists.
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

    // Extra: password reset - code good => set the new BCrypt hash and log them in.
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
    // Extra: OTP - just re-issues a code if they didn't get the first one.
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
