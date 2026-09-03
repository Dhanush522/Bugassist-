package dev.bugassist.domain;

import jakarta.persistence.*;
import java.time.Instant;

// Extra (in-app notifications): a simple in-app notification for one user - the little bell in the top bar reads these.
// separate from MembershipChangeRequest (which needs confirm/decline); these are just FYI.
@Entity
@Table(name = "notifications")
public class Notification {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private String id;

    @ManyToOne(optional = false)
    private User recipient;

    @Column(nullable = false, length = 500)
    private String message;

    // optional in-app link to jump to, e.g. "/bugs" - null means no link
    private String link;

    @Column(nullable = false)
    private boolean readFlag = false;

    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    public Notification() { }
    public Notification(User recipient, String message, String link) {
        this.recipient = recipient;
        this.message = message;
        this.link = link;
    }

    public String getId() { return id; }
    public User getRecipient() { return recipient; }
    public String getMessage() { return message; }
    public String getLink() { return link; }
    public boolean isRead() { return readFlag; }
    public void setRead(boolean read) { this.readFlag = read; }
    public Instant getCreatedAt() { return createdAt; }
}
