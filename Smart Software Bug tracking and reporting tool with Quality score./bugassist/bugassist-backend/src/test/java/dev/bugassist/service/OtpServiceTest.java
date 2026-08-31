package dev.bugassist.service;

import dev.bugassist.domain.OtpPurpose;
import dev.bugassist.domain.OtpToken;
import dev.bugassist.exception.ApiException;
import dev.bugassist.repository.OtpRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

// Tests for OtpService - repo and mail service mocked, but a real BCryptPasswordEncoder
// is used so the "correct code accepted / wrong code rejected" checks are genuine.
class OtpServiceTest {

    private OtpRepository otpRepo;
    private MailService mailService;
    private PasswordEncoder encoder;
    private OtpService service; // otp enabled

    @BeforeEach
    void setUp() {
        otpRepo = mock(OtpRepository.class);
        mailService = mock(MailService.class);
        encoder = new BCryptPasswordEncoder();
        // Dev mode: mail is NOT really delivered, so issue() echoes the code.
        when(mailService.isRealDelivery()).thenReturn(false);
        service = new OtpService(otpRepo, mailService, encoder, true);
    }

    // builds a token whose stored hash matches plainCode
    private OtpToken tokenFor(String plainCode, OtpPurpose purpose, Instant expiresAt) {
        return new OtpToken("user@bugassist.dev", encoder.encode(plainCode), purpose, expiresAt);
    }

    private Instant future() { return Instant.now().plus(5, ChronoUnit.MINUTES); }
    private Instant past() { return Instant.now().minus(1, ChronoUnit.MINUTES); }

    // ---------- issue ----------

    @Test
    @DisplayName("issue saves a token and emails the recipient")
    void issueSavesAndSends() {
        OtpService.Challenge ch = service.issue("User@Bugassist.dev", OtpPurpose.VERIFY_EMAIL);
        verify(otpRepo).save(any(OtpToken.class));
        verify(mailService).send(eq("User@Bugassist.dev"), anyString(), anyString());
        assertEquals(OtpPurpose.VERIFY_EMAIL, ch.purpose());
    }

    @Test
    @DisplayName("issue in dev mode returns a 6-digit devCode")
    void issueDevModeReturnsCode() {
        OtpService.Challenge ch = service.issue("user@bugassist.dev", OtpPurpose.LOGIN_2FA);
        assertNotNull(ch.devCode());
        assertTrue(ch.devCode().matches("\\d{6}"), "devCode should be 6 digits, was: " + ch.devCode());
    }

    @Test
    @DisplayName("issue in real-delivery mode does NOT echo the code")
    void issueRealDeliveryHidesCode() {
        when(mailService.isRealDelivery()).thenReturn(true);
        OtpService.Challenge ch = service.issue("user@bugassist.dev", OtpPurpose.LOGIN_2FA);
        assertNull(ch.devCode());
    }

    @Test
    @DisplayName("issue lowercases the email and hashes the code in the saved token")
    void issueStoresLowercasedHashedToken() {
        service.issue("MixedCase@Bugassist.DEV", OtpPurpose.RESET_PASSWORD);
        ArgumentCaptor<OtpToken> captor = ArgumentCaptor.forClass(OtpToken.class);
        verify(otpRepo).save(captor.capture());
        OtpToken saved = captor.getValue();
        assertEquals("mixedcase@bugassist.dev", saved.getEmail());
        assertNotNull(saved.getCodeHash());
        assertNotEquals(6, saved.getCodeHash().length(), "code must be hashed, not stored raw");
        assertTrue(saved.getExpiresAt().isAfter(Instant.now()), "token should expire in the future");
    }

    // ---------- verify: success ----------

    @Test
    @DisplayName("verify with the correct code succeeds and consumes the token")
    void verifyCorrectCode() {
        OtpToken token = tokenFor("123456", OtpPurpose.VERIFY_EMAIL, future());
        when(otpRepo.findTopByEmailIgnoreCaseAndPurposeAndConsumedFalseOrderByCreatedAtDesc(
                eq("user@bugassist.dev"), eq(OtpPurpose.VERIFY_EMAIL))).thenReturn(Optional.of(token));

        assertDoesNotThrow(() -> service.verify("user@bugassist.dev", OtpPurpose.VERIFY_EMAIL, "123456"));
        assertTrue(token.isConsumed(), "a successful verification marks the token consumed");
        verify(otpRepo).save(token);
    }

    @Test
    @DisplayName("verify trims surrounding whitespace from the submitted code")
    void verifyTrimsWhitespace() {
        OtpToken token = tokenFor("654321", OtpPurpose.LOGIN_2FA, future());
        when(otpRepo.findTopByEmailIgnoreCaseAndPurposeAndConsumedFalseOrderByCreatedAtDesc(
                anyString(), eq(OtpPurpose.LOGIN_2FA))).thenReturn(Optional.of(token));

        assertDoesNotThrow(() -> service.verify("user@bugassist.dev", OtpPurpose.LOGIN_2FA, "  654321  "));
        assertTrue(token.isConsumed());
    }

    // ---------- verify: failures ----------

    @Test
    @DisplayName("verify with a wrong code increments attempts and throws (400)")
    void verifyWrongCode() {
        OtpToken token = tokenFor("123456", OtpPurpose.VERIFY_EMAIL, future());
        when(otpRepo.findTopByEmailIgnoreCaseAndPurposeAndConsumedFalseOrderByCreatedAtDesc(
                anyString(), any())).thenReturn(Optional.of(token));

        ApiException ex = assertThrows(ApiException.class,
                () -> service.verify("user@bugassist.dev", OtpPurpose.VERIFY_EMAIL, "000000"));
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
        assertEquals(1, token.getAttempts(), "a wrong guess increments the attempt counter");
        assertFalse(token.isConsumed(), "a wrong guess must not consume the token");
    }

    @Test
    @DisplayName("verify with a null code is treated as an incorrect attempt")
    void verifyNullCode() {
        OtpToken token = tokenFor("123456", OtpPurpose.VERIFY_EMAIL, future());
        when(otpRepo.findTopByEmailIgnoreCaseAndPurposeAndConsumedFalseOrderByCreatedAtDesc(
                anyString(), any())).thenReturn(Optional.of(token));

        assertThrows(ApiException.class,
                () -> service.verify("user@bugassist.dev", OtpPurpose.VERIFY_EMAIL, null));
        assertEquals(1, token.getAttempts());
    }

    @Test
    @DisplayName("verify against an expired token throws and consumes it")
    void verifyExpiredToken() {
        OtpToken token = tokenFor("123456", OtpPurpose.VERIFY_EMAIL, past());
        when(otpRepo.findTopByEmailIgnoreCaseAndPurposeAndConsumedFalseOrderByCreatedAtDesc(
                anyString(), any())).thenReturn(Optional.of(token));

        ApiException ex = assertThrows(ApiException.class,
                () -> service.verify("user@bugassist.dev", OtpPurpose.VERIFY_EMAIL, "123456"));
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
        assertTrue(token.isConsumed(), "an expired token is burned so it cannot be retried");
    }

    @Test
    @DisplayName("verify with no active token throws (400)")
    void verifyNoActiveToken() {
        when(otpRepo.findTopByEmailIgnoreCaseAndPurposeAndConsumedFalseOrderByCreatedAtDesc(
                anyString(), any())).thenReturn(Optional.empty());

        ApiException ex = assertThrows(ApiException.class,
                () -> service.verify("user@bugassist.dev", OtpPurpose.VERIFY_EMAIL, "123456"));
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
    }

    @Test
    @DisplayName("verify once the attempt cap is hit throws and consumes the token")
    void verifyTooManyAttempts() {
        OtpToken token = tokenFor("123456", OtpPurpose.VERIFY_EMAIL, future());
        token.setAttempts(5); // MAX_ATTEMPTS
        when(otpRepo.findTopByEmailIgnoreCaseAndPurposeAndConsumedFalseOrderByCreatedAtDesc(
                anyString(), any())).thenReturn(Optional.of(token));

        ApiException ex = assertThrows(ApiException.class,
                () -> service.verify("user@bugassist.dev", OtpPurpose.VERIFY_EMAIL, "123456"));
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
        assertTrue(token.isConsumed());
    }

    @Test
    @DisplayName("isEnabled reflects the configured flag")
    void isEnabledFlag() {
        assertTrue(service.isEnabled());
        OtpService disabled = new OtpService(otpRepo, mailService, encoder, false);
        assertFalse(disabled.isEnabled());
    }
}
