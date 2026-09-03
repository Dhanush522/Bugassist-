package dev.bugassist.service;

import dev.bugassist.domain.OtpPurpose;
import dev.bugassist.domain.Role;
import dev.bugassist.domain.User;
import dev.bugassist.dto.AuthDtos.*;
import dev.bugassist.exception.ApiException;
import dev.bugassist.repository.InviteCodeRepository;
import dev.bugassist.repository.UserRepository;
import dev.bugassist.security.JwtService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

// Guards the auth fixes from the QA report: no privileged self-registration (AUTH-01),
// blocked/deleted accounts can't finish an OTP/reset flow (AUTH-04), and resend doesn't
// leak whether an account exists (ABUSE-01).
class AuthServiceSecurityTest {

    private UserRepository userRepo;
    private PasswordEncoder encoder;
    private JwtService jwtService;
    private AuthenticationManager authManager;
    private OtpService otpService;
    private InviteCodeRepository inviteRepo;
    private GoogleAuthService googleAuthService;
    private NotificationService notificationService;
    private AuthService auth;

    @BeforeEach
    void setUp() {
        userRepo = mock(UserRepository.class);
        encoder = mock(PasswordEncoder.class);
        jwtService = mock(JwtService.class);
        authManager = mock(AuthenticationManager.class);
        otpService = mock(OtpService.class);
        inviteRepo = mock(InviteCodeRepository.class);
        googleAuthService = mock(GoogleAuthService.class);
        notificationService = mock(NotificationService.class);
        auth = new AuthService(userRepo, encoder, jwtService, authManager, otpService, inviteRepo,
                googleAuthService, notificationService);
        when(encoder.encode(anyString())).thenReturn("hashed");
        when(jwtService.generateToken(any())).thenReturn("token");
    }

    private User user(String email, Role role) {
        return new User("Test User", email, "hashed", role);
    }

    @Test
    @DisplayName("AUTH-01: a public register that asks for ADMIN creates a pending REPORTER")
    void registerIgnoresClientRoleAndIsPending() {
        when(userRepo.existsByEmailIgnoreCase(anyString())).thenReturn(false);
        when(userRepo.count()).thenReturn(0L);

        auth.register(new RegisterRequest("Eve", "eve@x.com", "secret", Role.ADMIN));

        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        verify(userRepo).save(saved.capture());
        assertEquals(Role.REPORTER, saved.getValue().getRole(),
                "public registration must never honour a client-supplied privileged role");
        assertFalse(saved.getValue().isApproved(), "new sign-ups start pending admin approval");
        // admins/PMs are notified there's someone to approve
        verify(notificationService).notifyManagers(anyString(), anyString());
    }

    @Test
    @DisplayName("AUTH-04: a blocked user cannot complete 2FA login")
    void blockedUserCannotVerifyLogin() {
        User blocked = user("bob@x.com", Role.DEVELOPER);
        blocked.setBlocked(true);
        when(userRepo.findByEmailIgnoreCase("bob@x.com")).thenReturn(Optional.of(blocked));

        assertThrows(ApiException.class,
                () -> auth.verifyLogin(new VerifyRequest("bob@x.com", "123456", null)));
        verify(jwtService, never()).generateToken(any());
    }

    @Test
    @DisplayName("AUTH-04: a soft-deleted user cannot complete a password reset")
    void deletedUserCannotResetPassword() {
        User gone = user("ann@x.com", Role.REPORTER);
        gone.setDeleted(true);
        when(userRepo.findByEmailIgnoreCase("ann@x.com")).thenReturn(Optional.of(gone));

        assertThrows(ApiException.class,
                () -> auth.resetPassword(new ResetPasswordRequest("ann@x.com", "123456", "newpass")));
        verify(jwtService, never()).generateToken(any());
    }

    @Test
    @DisplayName("ABUSE-01: resend for an unknown email responds the same and issues nothing")
    void resendDoesNotLeakAccountExistence() {
        when(userRepo.existsByEmailIgnoreCase("ghost@x.com")).thenReturn(false);

        AuthStep step = auth.resend(new ResendRequest("ghost@x.com", "LOGIN_2FA"));

        assertNotNull(step, "must return a generic 'sent' response, not an error");
        verify(otpService, never()).issue(anyString(), any());
    }
}
