package dev.bugassist.service;

import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

/**
 * Optional <a href="https://github.com/pgvector/pgvector">pgvector</a> persistence
 * for semantic duplicate retrieval — the same approach gk267's report proposes,
 * but here it is fully optional and safe.
 *
 * <p><strong>Safety:</strong> it uses a <em>separate</em> table via native SQL
 * (never a JPA-mapped {@code vector} column), so the application schema does not
 * depend on the extension and the app always starts. It is disabled by default
 * ({@code bugassist.duplicate.pgvector=false}); when enabled it tries to create
 * the {@code vector} extension and its table at startup, and if that fails
 * (extension not installed) it simply <em>self-disables</em> and the system uses
 * the in-memory TF-IDF / embedding path instead. Nothing breaks.</p>
 *
 * <p>Enable it with the extension installed:
 * {@code CREATE EXTENSION vector;} then set the flag and reindex.</p>
 */
@Service
public class PgVectorStore {

    private static final Logger log = LoggerFactory.getLogger(PgVectorStore.class);

    private final JdbcTemplate jdbc;
    private final boolean enabled;
    private volatile boolean available = false;

    public PgVectorStore(JdbcTemplate jdbc,
                         @Value("${bugassist.duplicate.pgvector:false}") boolean enabled) {
        this.jdbc = jdbc;
        this.enabled = enabled;
    }

    public boolean isAvailable() { return available; }

    @PostConstruct
    void init() {
        if (!enabled) return;
        try {
            jdbc.execute("CREATE EXTENSION IF NOT EXISTS vector");
            jdbc.execute("CREATE TABLE IF NOT EXISTS bug_embeddings ("
                    + "bug_id varchar(64) PRIMARY KEY, embedding vector)");
            available = true;
            log.info("pgvector store enabled (table bug_embeddings ready).");
        } catch (Exception e) {
            available = false;
            log.warn("pgvector requested but unavailable ({}); falling back to in-memory similarity.", e.getMessage());
        }
    }

    /** Store or replace a bug's embedding. No-op when unavailable. */
    public void upsert(String bugId, float[] embedding) {
        if (!available || embedding == null || embedding.length == 0) return;
        String literal = toVectorLiteral(embedding);
        try {
            jdbc.update("INSERT INTO bug_embeddings (bug_id, embedding) VALUES (?, ?::vector) "
                    + "ON CONFLICT (bug_id) DO UPDATE SET embedding = EXCLUDED.embedding", bugId, literal);
        } catch (Exception e) {
            log.debug("pgvector upsert failed for {}: {}", bugId, e.getMessage());
        }
    }

    /** One nearest-neighbour hit: bug id + cosine similarity (0..1). */
    public record Hit(String bugId, double similarity) { }

    /**
     * Approximate nearest neighbours by cosine distance (the {@code <=>} operator),
     * excluding one id. Returns empty when unavailable.
     */
    public List<Hit> nearest(float[] query, int k, String excludeId) {
        if (!available || query == null || query.length == 0) return List.of();
        String literal = toVectorLiteral(query);
        try {
            return jdbc.query(
                "SELECT bug_id, 1 - (embedding <=> ?::vector) AS sim FROM bug_embeddings "
                    + "WHERE bug_id <> ? ORDER BY embedding <=> ?::vector LIMIT ?",
                (rs, i) -> new Hit(rs.getString("bug_id"), rs.getDouble("sim")),
                literal, excludeId == null ? "" : excludeId, literal, k);
        } catch (Exception e) {
            log.debug("pgvector query failed: {}", e.getMessage());
            return List.of();
        }
    }

    private static String toVectorLiteral(float[] v) {
        StringBuilder sb = new StringBuilder(v.length * 8);
        sb.append('[');
        for (int i = 0; i < v.length; i++) {
            if (i > 0) sb.append(',');
            sb.append(v[i]);
        }
        return sb.append(']').toString();
    }

    /** Utility for a reindex job to collect ids to (re)embed. */
    public List<String> toReindexList(List<String> allBugIds) {
        return available ? new ArrayList<>(allBugIds) : List.of();
    }
}
