package dev.bugassist.domain;

import jakarta.persistence.*;
import java.time.Instant;

// Essential 2 (role/project scoping): confirmed/active membership - rows only show up once the user accepts a change
// request, so this table is the real source of truth for project membership
@Entity
@Table(name = "project_memberships",
       uniqueConstraints = @UniqueConstraint(name = "uk_membership_user_project",
               columnNames = {"user_id", "project_id"}))
public class ProjectMembership {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private String id;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "user_id")
    private User user;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "project_id")
    private Project project;

    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    public ProjectMembership() { }

    public ProjectMembership(User user, Project project) {
        this.user = user;
        this.project = project;
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public User getUser() { return user; }
    public void setUser(User user) { this.user = user; }
    public Project getProject() { return project; }
    public void setProject(Project project) { this.project = project; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
