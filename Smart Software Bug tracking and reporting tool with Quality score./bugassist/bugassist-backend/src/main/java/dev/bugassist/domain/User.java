package dev.bugassist.domain;

import jakarta.persistence.*;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

// Essential 1 + 2: my user account. implements Spring's UserDetails so login and the role
// checks read straight off this. also carries the Extra flags - emailVerified, approved,
// blocked, gibberish strikes, soft-delete.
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

    // skill tags for devs (bug categories) - DeveloperSuggestionService uses this
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "user_skills", joinColumns = @JoinColumn(name = "user_id"))
    @Column(name = "skill")
    private Set<String> skills = new HashSet<>();

    private String color;

    // verified via OTP or not - left nullable so this column could be added to a
    // users table that already had rows; null just means treat as verified
    private Boolean emailVerified;

    // profile bio, user can edit this themselves
    @Column(length = 1000)
    private String bio;

    // free text background/experience field
    @Column(length = 1000)
    private String experience;

    // "Frontend" or "Backend" for devs/testers, set via the invite code
    private String specialty;

    // gets set true if the account is blocked, e.g. too many gibberish reports
    private Boolean blocked;

    // how many gibberish/placeholder reports in a row this user has submitted
    private Integer gibberishStrikes;

    // soft-delete - true means hidden from lists and login is blocked
    private Boolean deleted;

    // admin-approval gate for new sign-ups: false = waiting for an admin to assign a role and
    // send a company ID. null (legacy/seeded/Google users) counts as approved.
    private Boolean approved;

    public User() { }

    public User(String name, String email, String password, Role role) {
        this.name = name;
        this.email = email;
        this.password = password;
        this.role = role;
    }

    // --- UserDetails ---
    // Essential 2: this is where my role turns into a Spring authority ("ROLE_ADMIN" etc)
    // so hasRole(...) and @PreAuthorize actually have something to check.
    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return List.of(new SimpleGrantedAuthority("ROLE_" + role.name()));
    }
    @Override public String getUsername() { return email; }
    @Override public String getPassword() { return password; }
    @Override public boolean isAccountNonExpired() { return true; }
    @Override public boolean isAccountNonLocked() { return !Boolean.TRUE.equals(blocked); }
    @Override public boolean isCredentialsNonExpired() { return true; }
    @Override public boolean isEnabled() { return !Boolean.TRUE.equals(deleted); }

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
    // null (legacy/seeded users) counts as verified, only explicit false blocks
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
    public boolean isDeleted() { return Boolean.TRUE.equals(deleted); }
    public void setDeleted(boolean deleted) { this.deleted = deleted; }
    // only an explicit false means "still waiting for admin approval"
    public boolean isApproved() { return !Boolean.FALSE.equals(approved); }
    public void setApproved(boolean approved) { this.approved = approved; }
}
