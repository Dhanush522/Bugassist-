package dev.bugassist.dto;

import dev.bugassist.domain.Role;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public class AuthDtos {

    public record RegisterRequest(
            @NotBlank String name,
            @Email @NotBlank String email,
            @NotBlank @Size(min = 4, message = "Password must be at least 4 characters") String password,
            Role role) { }

    public record LoginRequest(
            @Email @NotBlank String email,
            @NotBlank String password) { }

    /**
     * Submitting a one-time code (registration email verify or login 2FA).
     * {@code companyId} is optional and only used on email verification: a valid
     * unused company ID upgrades the new account to DEVELOPER.
     */
    public record VerifyRequest(
            @Email @NotBlank String email,
            @NotBlank String code,
            String companyId) { }

    /** Ask for a fresh code. purpose = "VERIFY_EMAIL" or "LOGIN_2FA". */
    public record ResendRequest(
            @Email @NotBlank String email,
            @NotBlank String purpose) { }

    /** Step 1 of a password reset — request a code to the account's email. */
    public record ForgotPasswordRequest(
            @Email @NotBlank String email) { }

    /** Step 2 of a password reset — submit the code and choose a new password. */
    public record ResetPasswordRequest(
            @Email @NotBlank String email,
            @NotBlank String code,
            @NotBlank @Size(min = 4, message = "Password must be at least 4 characters") String newPassword) { }

    public record AuthResponse(String token, UserDto user) { }

    /**
     * A single response shape for every auth step. When {@code status} is
     * "AUTHENTICATED" the {@code token}/{@code user} are set; when "OTP_SENT" a
     * code has been issued and the client must submit it. {@code devCode} is
     * populated only in dev mode (no SMTP) so the flow is testable without email.
     */
    public record AuthStep(String status, String email, String purpose,
                           String message, String devCode, String token, UserDto user) {

        public static AuthStep otpSent(String email, String purpose, String message, String devCode) {
            return new AuthStep("OTP_SENT", email, purpose, message, devCode, null, null);
        }

        public static AuthStep authenticated(String token, UserDto user) {
            return new AuthStep("AUTHENTICATED", user.email(), null, null, null, token, user);
        }
    }
}
