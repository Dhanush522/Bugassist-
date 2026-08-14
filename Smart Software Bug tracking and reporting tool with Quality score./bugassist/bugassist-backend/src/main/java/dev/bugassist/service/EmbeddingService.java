package dev.bugassist.service;

import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Optional semantic-embedding similarity via a free local Ollama embedding model
 * (e.g. {@code nomic-embed-text}). This is the same family of technique the
 * competitors use (gk267: pgvector; hr200: SBERT+FAISS) — but here it is
 * <strong>free, local, and optional</strong>: enabled only when both
 * {@code bugassist.duplicate.use-embeddings=true} and an embedding model are
 * available, otherwise the system uses the deterministic TF-IDF path. This lets
 * the dissertation compare TF-IDF vs embeddings without paid APIs or extra infra.
 *
 * <p>Persistence upgrade path (documented, not required): store these vectors in
 * a Postgres {@code vector} column via the <em>pgvector</em> extension and do
 * approximate nearest-neighbour search in the database. The app does not depend
 * on pgvector so it always runs; embeddings are computed on demand here.</p>
 */
@Service
public class EmbeddingService {

    private final ObjectProvider<EmbeddingModel> embeddingProvider;
    private final boolean useEmbeddings;

    public EmbeddingService(ObjectProvider<EmbeddingModel> embeddingProvider,
                            @Value("${bugassist.duplicate.use-embeddings:false}") boolean useEmbeddings) {
        this.embeddingProvider = embeddingProvider;
        this.useEmbeddings = useEmbeddings;
    }

    public boolean isEnabled() {
        return useEmbeddings && embeddingProvider.getIfAvailable() != null;
    }

    /** Embed text, or return null when embeddings are off/unavailable or on any error. */
    public float[] embed(String text) {
        if (!isEnabled() || text == null || text.isBlank()) return null;
        try {
            EmbeddingModel model = embeddingProvider.getIfAvailable();
            if (model == null) return null;
            return model.embed(text);
        } catch (Exception e) {
            return null;   // Ollama down / model missing -> caller falls back to TF-IDF
        }
    }

    /** Cosine similarity of two embedding vectors (0..1, clamped). */
    public double cosine(float[] a, float[] b) {
        if (a == null || b == null || a.length == 0 || a.length != b.length) return 0;
        double dot = 0, na = 0, nb = 0;
        for (int i = 0; i < a.length; i++) {
            dot += a[i] * b[i];
            na += a[i] * a[i];
            nb += b[i] * b[i];
        }
        if (na == 0 || nb == 0) return 0;
        double c = dot / (Math.sqrt(na) * Math.sqrt(nb));
        return Math.max(0, Math.min(1, c));
    }
}
