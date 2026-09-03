package dev.bugassist.service;

import dev.bugassist.domain.OtpPurpose;
import dev.bugassist.domain.OtpToken;
import dev.bugassist.exception.ApiException;
import dev.bugassist.repository.OtpRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

// Extra: OTP email verification + login 2FA (also ties into Optional: email notifications).
// Handles OTP codes for email verification and login 2FA - 6 digits, hashed at rest,
// expire after 5 min, single-use, locked out after 5 wrong attempts.
@Service
public class OtpService {

    private static final SecureRandom RNG = new SecureRandom();
    private static final int EXPIRY_MINUTES = 5;
    private static final int MAX_ATTEMPTS = 5;

    private final OtpRepository otpRepo;
    private final MailService mailService;
    private final PasswordEncoder encoder;
    private final boolean otpEnabled;

    public OtpService(OtpRepository otpRepo, MailService mailService, PasswordEncoder encoder,
                      @Value("${bugassist.auth.otp-enabled:true}") boolean otpEnabled) {
        this.otpRepo = otpRepo;
        this.mailService = mailService;
        this.encoder = encoder;
        this.otpEnabled = otpEnabled;
    }

    public boolean isEnabled() { return otpEnabled; }

    /** A generated challenge. {@code devCode} is non-null only in dev mode (no SMTP). */
    public record Challenge(String email, OtpPurpose purpose, String devCode) { }

    // Extra: OTP - make a 6-digit code, save only its hash, and mail it out.
    /** Create a code, store its hash, and email it (or log it in dev). */
    @Transactional
    public Challenge issue(String email, OtpPurpose purpose) {
        // any previous unused code for this email+purpose dies now - resending replaces,
        // it doesn't stack, so an old code can never be accepted after a new one is sent
        otpRepo.invalidateActive(email.toLowerCase(), purpose);
        String code = String.format("%06d", RNG.nextInt(1_000_000));
        OtpToken token = new OtpToken(email.toLowerCase(), encoder.encode(code), purpose,
                Instant.now().plus(EXPIRY_MINUTES, ChronoUnit.MINUTES));
        otpRepo.save(token);

        String what = switch (purpose) {
            case VERIFY_EMAIL -> "verify your BugAssist email";
            case LOGIN_2FA -> "complete your BugAssist sign-in";
            case RESET_PASSWORD -> "reset your BugAssist password";
        };
        String subject = purpose == OtpPurpose.RESET_PASSWORD
                ? "Your BugAssist password-reset code" : "Your BugAssist verification code";
        mailService.send(email, subject,
                "Your code to " + what + " is: " + code
                        + "\nIt expires in " + EXPIRY_MINUTES + " minutes. If you didn't request this, ignore this email.");

        // Only reveal the code to the client when we are NOT really emailing it.
        return new Challenge(email, purpose, mailService.isRealDelivery() ? null : code);
    }

    // Extra: OTP - check the code they typed. expiry, too-many-tries and wrong-code all bail here.
    /** Verify a submitted code. Throws a clear ApiException on any failure. */
    public void verify(String email, OtpPurpose purpose, String code) {
        OtpToken token = otpRepo
                .findTopByEmailIgnoreCaseAndPurposeAndConsumedFalseOrderByCreatedAtDesc(email.toLowerCase(), purpose)
                .orElseThrow(() -> ApiException.badRequest("No active code. Please request a new one."));

        if (Instant.now().isAfter(token.getExpiresAt())) {
            token.setConsumed(true);
            otpRepo.save(token);
            throw ApiException.badRequest("That code has expired. Please request a new one.");
        }
        if (token.getAttempts() >= MAX_ATTEMPTS) {
            token.setConsumed(true);
            otpRepo.save(token);
            throw ApiException.badRequest("Too many attempts. Please request a new code.");
        }
        if (code == null || !encoder.matches(code.trim(), token.getCodeHash())) {
            token.setAttempts(token.getAttempts() + 1);
            otpRepo.save(token);
            throw ApiException.badRequest("Incorrect code. Please try again.");
        }
        token.setConsumed(true);
        otpRepo.save(token);
    }
}
