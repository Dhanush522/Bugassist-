package dev.bugassist.domain;

import jakarta.persistence.*;
import java.time.Instant;

// one comment left on a bug by a dev/admin (or the reporter)
// Essential 10: comments (and dashboard)
@Entity
@Table(name = "comments")
public class Comment {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private String id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "bug_id")
    private Bug bug;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "author_id")
    private User author;

    @Column(nullable = false, length = 2000)
    private String text;

    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    public Comment() { }
    public Comment(Bug bug, User author, String text) {
        this.bug = bug; this.author = author; this.text = text;
    }

    public String getId() { return id; }
    public Bug getBug() { return bug; }
    public void setBug(Bug bug) { this.bug = bug; }
    public User getAuthor() { return author; }
    public void setAuthor(User author) { this.author = author; }
    public String getText() { return text; }
    public void setText(String text) { this.text = text; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
