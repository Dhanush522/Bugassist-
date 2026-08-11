package dev.bugassist.domain;

import jakarta.persistence.*;
import java.time.Instant;

/**
 * A single-use "company ID" an admin generates for a new hire. A new user who
 * enters a valid unused code when verifying their email is upgraded to the
 * code's role (always DEVELOPER in this build). This is an ADDITIONAL onboarding
 * path — admins can still assign roles manually from the Team page.
 */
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
    private Role role;           // always DEVELOPER (kept as a field for future-proofing)

    @Column(nullable = false)
    private boolean used = false;

    private String usedByEmail;

    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    public InviteCode() { }
    public InviteCode(String code, Role role) {
        this.code = code; this.role = role;
    }

    public String getId() { return id; }
    public String getCode() { return code; }
    public Role getRole() { return role; }
    public boolean isUsed() { return used; }
    public void setUsed(boolean used) { this.used = used; }
    public String getUsedByEmail() { return usedByEmail; }
    public void setUsedByEmail(String usedByEmail) { this.usedByEmail = usedByEmail; }
    public Instant getCreatedAt() { return createdAt; }
}
