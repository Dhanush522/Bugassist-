package dev.bugassist.domain;

import jakarta.persistence.*;
import java.time.Instant;

// Extra (OTP email verification + 2FA): one-time code for email verify / login 2FA - we only keep the bcrypt hash of it,
// plus expiry, attempt count and a used flag so it can't be replayed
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
