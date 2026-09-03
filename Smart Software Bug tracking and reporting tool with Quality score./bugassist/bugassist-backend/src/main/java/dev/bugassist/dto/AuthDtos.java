package dev.bugassist.dto;

import dev.bugassist.domain.Role;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

// Essential 1: all the request/response shapes for my auth endpoints, kept in one place.
// covers login/register plus the Extra bits - OTP verify, resend, forgot/reset, finish sign-up.
public class AuthDtos {

    public record RegisterRequest(
            @NotBlank String name,
            @Email @NotBlank String email,
            @NotBlank @Size(min = 4, message = "Password must be at least 4 characters") String password,
            Role role) { }

    public record LoginRequest(
            @Email @NotBlank String email,
            @NotBlank String password) { }

    // submitting the otp (email verify or login 2FA) - companyId is optional, a valid one upgrades the role
    public record VerifyRequest(
            @Email @NotBlank String email,
            @NotBlank String code,
            String companyId) { }

    // request a new code, purpose is "VERIFY_EMAIL" or "LOGIN_2FA"
    public record ResendRequest(
            @Email @NotBlank String email,
            @NotBlank String purpose) { }

    // step 1 of password reset - sends a code to the account's email
    public record ForgotPasswordRequest(
            @Email @NotBlank String email) { }

    // step 2 - submit the code plus the new password
    public record ResetPasswordRequest(
            @Email @NotBlank String email,
            @NotBlank String code,
            @NotBlank @Size(min = 4, message = "Password must be at least 4 characters") String newPassword) { }

    // finish sign-up: a pending user starts the flow with their email + the company ID an admin
    // emailed them; that sends the verification code they then submit via register/verify.
    public record FinishRequest(
            @Email @NotBlank String email,
            @NotBlank String companyId) { }

    public record AuthResponse(String token, UserDto user) { }

    // one shape for every auth step - "AUTHENTICATED" sets token/user, "OTP_SENT" means go submit
    // the code, "PENDING_APPROVAL" means a new sign-up is waiting for an admin. devCode only shows
    // up in dev mode when there's no SMTP set up
    public record AuthStep(String status, String email, String purpose,
                           String message, String devCode, String token, UserDto user) {

        public static AuthStep otpSent(String email, String purpose, String message, String devCode) {
            return new AuthStep("OTP_SENT", email, purpose, message, devCode, null, null);
        }

        public static AuthStep authenticated(String token, UserDto user) {
            return new AuthStep("AUTHENTICATED", user.email(), null, null, null, token, user);
        }

        public static AuthStep pendingApproval(String email, String message) {
            return new AuthStep("PENDING_APPROVAL", email, null, message, null, null, null);
        }
    }
}
