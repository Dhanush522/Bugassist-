package dev.bugassist.service;

import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

// Optional pgvector persistence for semantic duplicate search. Uses a plain native-SQL
// table (not a JPA vector column) so the schema doesn't depend on the extension being
// installed. Off by default; if the extension's missing it just self-disables and the
// app falls back to the in-memory TF-IDF path - nothing breaks.
// To turn on: CREATE EXTENSION vector; then flip the flag and reindex.
// Optional (stretch): embeddings / pgvector for ANN duplicate search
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

    // saves/replaces a bug's embedding, does nothing if the store isn't available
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

    // one nearest-neighbour hit: bug id + cosine similarity
    public record Hit(String bugId, double similarity) { }

    // ANN search via the <=> cosine distance operator, skips one id, empty list if not available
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

    // helper for a reindex job - just the ids that need (re)embedding
    public List<String> toReindexList(List<String> allBugIds) {
        return available ? new ArrayList<>(allBugIds) : List.of();
    }
}
