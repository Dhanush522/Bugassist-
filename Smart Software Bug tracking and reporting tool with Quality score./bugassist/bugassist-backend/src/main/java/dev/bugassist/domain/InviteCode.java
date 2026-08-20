package dev.bugassist.domain;

import jakarta.persistence.*;
import java.time.Instant;

/**
 * A single-use "company ID" an admin generates for a developer or tester. A new
 * user who enters a valid unused code at sign-up is upgraded to that role and
 * specialty. This replaces choosing a role directly at registration.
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
    private Role role;           // DEVELOPER or TESTER

    private String specialty;    // "Frontend" or "Backend"

    @Column(nullable = false)
    private boolean used = false;

    private String usedByEmail;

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
    public Instant getCreatedAt() { return createdAt; }
}
