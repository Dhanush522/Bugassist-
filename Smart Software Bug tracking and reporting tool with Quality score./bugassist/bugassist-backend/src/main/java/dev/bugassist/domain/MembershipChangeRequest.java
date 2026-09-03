package dev.bugassist.domain;

import jakarta.persistence.*;
import java.time.Instant;

// Essential 2 (team management): admin creates this to add/remove someone from a project, but it only actually
// takes effect once the target user confirms it
@Entity
@Table(name = "membership_change_requests")
public class MembershipChangeRequest {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private String id;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "target_user_id")
    private User targetUser;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "project_id")
    private Project project;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private MembershipAction action;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private MembershipStatus status = MembershipStatus.PENDING;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "initiated_by_id")
    private User initiatedBy;

    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    private Instant resolvedAt;

    public MembershipChangeRequest() { }

    public MembershipChangeRequest(User targetUser, Project project,
                                   MembershipAction action, User initiatedBy) {
        this.targetUser = targetUser;
        this.project = project;
        this.action = action;
        this.initiatedBy = initiatedBy;
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public User getTargetUser() { return targetUser; }
    public void setTargetUser(User targetUser) { this.targetUser = targetUser; }
    public Project getProject() { return project; }
    public void setProject(Project project) { this.project = project; }
    public MembershipAction getAction() { return action; }
    public void setAction(MembershipAction action) { this.action = action; }
    public MembershipStatus getStatus() { return status; }
    public void setStatus(MembershipStatus status) { this.status = status; }
    public User getInitiatedBy() { return initiatedBy; }
    public void setInitiatedBy(User initiatedBy) { this.initiatedBy = initiatedBy; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    public Instant getResolvedAt() { return resolvedAt; }
    public void setResolvedAt(Instant resolvedAt) { this.resolvedAt = resolvedAt; }
}
