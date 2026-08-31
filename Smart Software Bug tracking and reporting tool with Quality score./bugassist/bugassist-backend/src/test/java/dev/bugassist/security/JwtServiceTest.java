package dev.bugassist.security;

import dev.bugassist.domain.Role;
import dev.bugassist.domain.User;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Arrays;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.*;

// Tests for JwtService - the @Value fields (secret, expiry) are injected directly with
// ReflectionTestUtils since there's no Spring context. Secret is 48 bytes to meet HS256's minimum key size.
class JwtServiceTest {

    private JwtService service;
    private User user;

    private static String base64Key(byte fill) {
        byte[] bytes = new byte[48];
        Arrays.fill(bytes, fill);
        return Base64.getEncoder().encodeToString(bytes);
    }

    @BeforeEach
    void setUp() {
        service = new JwtService();
        ReflectionTestUtils.setField(service, "secret", base64Key((byte) 1));
        ReflectionTestUtils.setField(service, "expirationMs", 3_600_000L); // 1 hour
        user = new User("Ada", "ada@bugassist.dev", "hash", Role.DEVELOPER);
    }

    @Test
    @DisplayName("generateToken produces a non-empty, three-part JWT")
    void generateTokenShape() {
        String token = service.generateToken(user);
        assertNotNull(token);
        assertFalse(token.isBlank());
        assertEquals(3, token.split("\\.").length, "a JWS has header.payload.signature");
    }

    @Test
    @DisplayName("extractUsername returns the subject (the user's username/email)")
    void extractUsernameRoundTrip() {
        String token = service.generateToken(user);
        assertEquals(user.getUsername(), service.extractUsername(token));
        assertEquals("ada@bugassist.dev", service.extractUsername(token));
    }

    @Test
    @DisplayName("isValid is true for a fresh token and its owner")
    void validTokenValidates() {
        String token = service.generateToken(user);
        assertTrue(service.isValid(token, user));
    }

    @Test
    @DisplayName("isValid is false when the token subject does not match the user")
    void mismatchedUserIsNotValid() {
        String token = service.generateToken(user);
        User other = new User("Bob", "bob@bugassist.dev", "hash", Role.REPORTER);
        assertFalse(service.isValid(token, other));
    }

    @Test
    @DisplayName("garbage token is rejected (parsing throws JwtException)")
    void garbageTokenRejected() {
        assertThrows(JwtException.class, () -> service.extractUsername("not.a.jwt"));
    }

    @Test
    @DisplayName("tampered token is rejected (signature no longer verifies)")
    void tamperedTokenRejected() {
        String token = service.generateToken(user);
        // Flip the last character of the signature.
        char last = token.charAt(token.length() - 1);
        String tampered = token.substring(0, token.length() - 1) + (last == 'A' ? 'B' : 'A');
        assertThrows(JwtException.class, () -> service.extractUsername(tampered));
    }

    @Test
    @DisplayName("token signed with a different secret fails signature verification")
    void wrongSecretRejected() {
        JwtService other = new JwtService();
        ReflectionTestUtils.setField(other, "secret", base64Key((byte) 9));
        ReflectionTestUtils.setField(other, "expirationMs", 3_600_000L);
        String foreignToken = other.generateToken(user);
        assertThrows(JwtException.class, () -> service.extractUsername(foreignToken));
    }

    @Test
    @DisplayName("expired token is invalid (parsing throws ExpiredJwtException)")
    void expiredTokenRejected() {
        ReflectionTestUtils.setField(service, "expirationMs", -1_000L); // already expired
        String token = service.generateToken(user);
        assertThrows(ExpiredJwtException.class, () -> service.isValid(token, user));
    }

    @Test
    @DisplayName("empty token string is rejected")
    void emptyTokenRejected() {
        assertThrows(Exception.class, () -> service.extractUsername(""));
    }

    @Test
    @DisplayName("null token is rejected")
    void nullTokenRejected() {
        assertThrows(Exception.class, () -> service.extractUsername(null));
    }
}
