package dev.bugassist.domain;

import jakarta.persistence.*;
import java.time.Instant;

/**
 * A one-time passcode for email verification or login 2FA. The code itself is
 * stored only as a BCrypt hash (OWASP: never store the plain secret); it has a
 * short expiry, a max-attempts limit and is single-use.
 */
@Entity
@Table(name = "otp_tokens")
public class OtpToken {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private String id;

    @Column(nullable = false)
    private String email;

    @Column(nullable = false)
    private String codeHash;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private OtpPurpose purpose;

    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    @Column(nullable = false)
    private Instant expiresAt;

    @Column(nullable = false)
    private int attempts = 0;

    @Column(nullable = false)
    private boolean consumed = false;

    public OtpToken() { }
    public OtpToken(String email, String codeHash, OtpPurpose purpose, Instant expiresAt) {
        this.email = email; this.codeHash = codeHash; this.purpose = purpose; this.expiresAt = expiresAt;
    }

    public String getId() { return id; }
    public String getEmail() { return email; }
    public String getCodeHash() { return codeHash; }
    public OtpPurpose getPurpose() { return purpose; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getExpiresAt() { return expiresAt; }
    public int getAttempts() { return attempts; }
    public void setAttempts(int attempts) { this.attempts = attempts; }
    public boolean isConsumed() { return consumed; }
    public void setConsumed(boolean consumed) { this.consumed = consumed; }
}
