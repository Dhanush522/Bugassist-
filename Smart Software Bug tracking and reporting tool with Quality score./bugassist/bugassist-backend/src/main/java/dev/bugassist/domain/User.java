package dev.bugassist.domain;

import jakarta.persistence.*;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Entity
@Table(name = "users")
public class User implements UserDetails {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private String id;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false, unique = true)
    private String email;

    @Column(nullable = false)
    private String password;   // BCrypt-hashed

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Role role = Role.REPORTER;

    /** Developer skill areas (bug categories). Used by DeveloperSuggestionService. */
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "user_skills", joinColumns = @JoinColumn(name = "user_id"))
    @Column(name = "skill")
    private Set<String> skills = new HashSet<>();

    private String color;

    /**
     * Whether the account's email has been verified via OTP. Nullable so the
     * column can be added to a users table that already has rows — existing
     * (legacy/seeded) users with null are treated as verified.
     */
    private Boolean emailVerified;

    /** Short profile bio (editable by the user). */
    @Column(length = 1000)
    private String bio;

    /** Free-text experience / background (editable by the user). */
    @Column(length = 1000)
    private String experience;

    /** For developers/testers: "Frontend" or "Backend". Set via the admin company-ID. */
    private String specialty;

    /** True once the account is blocked (e.g. repeated gibberish reports). */
    private Boolean blocked;

    /** Count of consecutive gibberish/placeholder reports submitted. */
    private Integer gibberishStrikes;

    public User() { }

    public User(String name, String email, String password, Role role) {
        this.name = name;
        this.email = email;
        this.password = password;
        this.role = role;
    }

    // --- UserDetails ---
    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return List.of(new SimpleGrantedAuthority("ROLE_" + role.name()));
    }
    @Override public String getUsername() { return email; }
    @Override public String getPassword() { return password; }
    @Override public boolean isAccountNonExpired() { return true; }
    @Override public boolean isAccountNonLocked() { return !Boolean.TRUE.equals(blocked); }
    @Override public boolean isCredentialsNonExpired() { return true; }
    @Override public boolean isEnabled() { return true; }

    // --- getters / setters ---
    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public void setPassword(String password) { this.password = password; }
    public Role getRole() { return role; }
    public void setRole(Role role) { this.role = role; }
    public Set<String> getSkills() { return skills; }
    public void setSkills(Set<String> skills) { this.skills = skills; }
    public String getColor() { return color; }
    public void setColor(String color) { this.color = color; }
    public Boolean getEmailVerified() { return emailVerified; }
    public void setEmailVerified(Boolean emailVerified) { this.emailVerified = emailVerified; }
    /** Legacy/seeded users (null) count as verified; only an explicit false blocks. */
    public boolean isEmailVerified() { return !Boolean.FALSE.equals(emailVerified); }
    public String getBio() { return bio; }
    public void setBio(String bio) { this.bio = bio; }
    public String getExperience() { return experience; }
    public void setExperience(String experience) { this.experience = experience; }
    public String getSpecialty() { return specialty; }
    public void setSpecialty(String specialty) { this.specialty = specialty; }
    public boolean isBlocked() { return Boolean.TRUE.equals(blocked); }
    public void setBlocked(Boolean blocked) { this.blocked = blocked; }
    public int getGibberishStrikes() { return gibberishStrikes == null ? 0 : gibberishStrikes; }
    public void setGibberishStrikes(int n) { this.gibberishStrikes = n; }
}
