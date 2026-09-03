package dev.bugassist.domain;

import jakarta.persistence.*;
import java.time.Instant;

// metadata for an uploaded screenshot or file
// Essential 5: structured bug reporting (screenshot / file-evidence upload)
@Entity
@Table(name = "attachments")
public class Attachment {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private String id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "bug_id")
    private Bug bug;

    @Column(nullable = false)
    private String filename;

    @Column(nullable = false)
    private String storagePath;   // path on disk under storage dir

    private String contentType;
    private long size;

    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    public Attachment() { }
    public Attachment(Bug bug, String filename, String storagePath, String contentType, long size) {
        this.bug = bug; this.filename = filename; this.storagePath = storagePath;
        this.contentType = contentType; this.size = size;
    }

    public String getId() { return id; }
    public Bug getBug() { return bug; }
    public void setBug(Bug bug) { this.bug = bug; }
    public String getFilename() { return filename; }
    public void setFilename(String filename) { this.filename = filename; }
    public String getStoragePath() { return storagePath; }
    public void setStoragePath(String storagePath) { this.storagePath = storagePath; }
    public String getContentType() { return contentType; }
    public void setContentType(String contentType) { this.contentType = contentType; }
    public long getSize() { return size; }
    public void setSize(long size) { this.size = size; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
