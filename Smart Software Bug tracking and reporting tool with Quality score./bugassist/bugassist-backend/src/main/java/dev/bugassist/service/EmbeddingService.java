package dev.bugassist.service;

import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

// Optional semantic similarity via a local Ollama embedding model (e.g. nomic-embed-text).
// Free and local - only kicks in when the flag's on and a model's actually available,
// otherwise falls back to plain TF-IDF. Vectors could later be persisted via pgvector
// for ANN search, but that's not required - embeddings are just computed on demand here.
// Optional (stretch): ML / embeddings for duplicate detection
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

    // returns null if embeddings are off, unavailable, or anything goes wrong
    public float[] embed(String text) {
        if (!isEnabled() || text == null || text.isBlank()) return null;
        try {
            EmbeddingModel model = embeddingProvider.getIfAvailable();
            if (model == null) return null;
            return model.embed(text);
        } catch (Exception e) {
            return null;   // Ollama down or no model - caller falls back to TF-IDF
        }
    }

    // cosine similarity between two vectors, clamped to 0..1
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
