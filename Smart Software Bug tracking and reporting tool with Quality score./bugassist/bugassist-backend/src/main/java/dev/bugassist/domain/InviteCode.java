package dev.bugassist.domain;

import jakarta.persistence.*;
import java.time.Instant;

// Extra (company-ID onboarding): single-use invite code admin hands out for a dev/tester - entering it at signup
// upgrades the new account to that role + specialty instead of picking a role directly
@Entity
@Table(name = "invite_codes")
public class InviteCode {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private String id;

    @Column(nullable = false, unique = true)
    private String code;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Role role;           // DEVELOPER or TESTER

    private String specialty;    // "Frontend" or "Backend"

    @Column(nullable = false)
    private boolean used = false;

    private String usedByEmail;

    // when an admin generates a code to approve a specific sign-up, it's bound to that user's
    // email so only they can redeem it. null = an open code anyone can use.
    private String targetEmail;

    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    public InviteCode() { }
    public InviteCode(String code, Role role, String specialty) {
        this.code = code; this.role = role; this.specialty = specialty;
    }

    public String getId() { return id; }
    public String getCode() { return code; }
    public Role getRole() { return role; }
    public String getSpecialty() { return specialty; }
    public boolean isUsed() { return used; }
    public void setUsed(boolean used) { this.used = used; }
    public String getUsedByEmail() { return usedByEmail; }
    public void setUsedByEmail(String usedByEmail) { this.usedByEmail = usedByEmail; }
    public String getTargetEmail() { return targetEmail; }
    public void setTargetEmail(String targetEmail) { this.targetEmail = targetEmail; }
    public Instant getCreatedAt() { return createdAt; }
}
