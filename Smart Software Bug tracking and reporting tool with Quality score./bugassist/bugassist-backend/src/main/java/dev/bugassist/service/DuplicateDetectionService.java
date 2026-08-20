package dev.bugassist.service;

import dev.bugassist.domain.Bug;
import dev.bugassist.domain.BugStatus;
import dev.bugassist.repository.BugRepository;
import org.springframework.stereotype.Service;

import java.util.*;

/**
 * Rule Engine 2 — Duplicate detection (essential req #12).
 *
 * <p>Upgraded from plain token Jaccard overlap to a proper
 * <strong>TF&ndash;IDF + cosine similarity</strong> model (see {@link NlpSupport}).
 * This is a standard Information-Retrieval technique: distinctive words such as
 * "debit" or "timeout" are weighted up while boilerplate words are weighted
 * down, so the similarity score reflects meaningful overlap rather than shared
 * filler. Small, transparent boosts are added when two reports share a project
 * or category. The whole computation is deterministic and explainable.</p>
 */
@Service
public class DuplicateDetectionService {

    /** Minimum blended similarity for a candidate to be surfaced as a possible duplicate. */
    private static final double THRESHOLD = 0.18;

    private final BugRepository bugRepo;
    private final NlpSupport nlp;
    private final EmbeddingService embeddingService;
    private final PgVectorStore pgVectorStore;

    public DuplicateDetectionService(BugRepository bugRepo, NlpSupport nlp,
                                     EmbeddingService embeddingService, PgVectorStore pgVectorStore) {
        this.bugRepo = bugRepo;
        this.nlp = nlp;
        this.embeddingService = embeddingService;
        this.pgVectorStore = pgVectorStore;
    }

    public record Match(Bug bug, double similarity) { }

    private String textOf(Bug b) {
        return (b.getTitle() == null ? "" : b.getTitle()) + " "
             + (b.getDescription() == null ? "" : b.getDescription()) + " "
             + (b.getSteps() == null ? "" : b.getSteps()) + " "
             + (b.getActual() == null ? "" : b.getActual());
    }

    /** Field-based boosts shared by findDuplicates and single-pair similarity. */
    private double boost(Bug a, Bug b) {
        double boost = 0;
        if (a.getProject() != null && b.getProject() != null
                && Objects.equals(a.getProject().getId(), b.getProject().getId())) boost += 0.06;
        if (a.getCategory() != null && a.getCategory().equals(b.getCategory())) boost += 0.05;
        return boost;
    }

    /**
     * Similarity of a candidate against one other bug, computed with an IDF model
     * built over just the two documents plus (optionally) the wider corpus. Used
     * by the contrastive engine for a specific pair.
     */
    public double similarity(Bug candidate, Bug other) {
        List<String> ca = nlp.tokenize(textOf(candidate));
        List<String> ob = nlp.tokenize(textOf(other));
        Map<String, Double> idf = nlp.buildIdf(List.of(ca, ob));
        double cos = nlp.cosine(nlp.tfidf(ca, idf), nlp.tfidf(ob, idf));
        // Optionally blend in semantic-embedding cosine (free local Ollama) when enabled.
        if (embeddingService.isEnabled()) {
            float[] ea = embeddingService.embed(textOf(candidate));
            float[] eb = embeddingService.embed(textOf(other));
            if (ea != null && eb != null) cos = 0.5 * cos + 0.5 * embeddingService.cosine(ea, eb);
        }
        return Math.min(1.0, cos + boost(candidate, other));
    }

    /**
     * Find likely duplicates for a candidate (persisted or transient). Builds a
     * TF&ndash;IDF space over the whole open-bug corpus so term weights reflect
     * how common each word is across the project's history.
     */
    public List<Match> findDuplicates(Bug candidate) {
        String excludeId = candidate.getId() == null ? "__none__" : candidate.getId();
        List<Bug> pool = new ArrayList<>();
        for (Bug b : bugRepo.findDuplicateCandidates(excludeId)) {
            if (b.getStatus() != BugStatus.DUPLICATE) pool.add(b);
        }
        if (pool.isEmpty()) return List.of();

        // Optional pgvector retrieval: shortlist the semantically-nearest candidates
        // (scalable ANN) before the explainable TF-IDF/embedding rerank. Safe no-op
        // when pgvector is disabled/unavailable.
        if (pgVectorStore.isAvailable() && embeddingService.isEnabled()) {
            float[] q = embeddingService.embed(textOf(candidate));
            var hits = q == null ? List.<PgVectorStore.Hit>of() : pgVectorStore.nearest(q, 25, excludeId);
            if (!hits.isEmpty()) {
                Set<String> near = new HashSet<>();
                for (var h : hits) near.add(h.bugId());
                List<Bug> shortlisted = new ArrayList<>();
                for (Bug b : pool) if (near.contains(b.getId())) shortlisted.add(b);
                if (!shortlisted.isEmpty()) pool = shortlisted;
            }
        }

        // Build the corpus: every candidate document plus the new report.
        List<List<String>> corpus = new ArrayList<>(pool.size() + 1);
        List<List<String>> poolTokens = new ArrayList<>(pool.size());
        for (Bug b : pool) {
            List<String> t = nlp.tokenize(textOf(b));
            poolTokens.add(t);
            corpus.add(t);
        }
        List<String> candTokens = nlp.tokenize(textOf(candidate));
        corpus.add(candTokens);

        Map<String, Double> idf = nlp.buildIdf(corpus);
        Map<String, Double> candVec = nlp.tfidf(candTokens, idf);

        boolean useEmb = embeddingService.isEnabled();
        float[] candEmb = useEmb ? embeddingService.embed(textOf(candidate)) : null;

        List<Match> matches = new ArrayList<>();
        for (int i = 0; i < pool.size(); i++) {
            double cos = nlp.cosine(candVec, nlp.tfidf(poolTokens.get(i), idf));
            if (candEmb != null) {
                float[] e = embeddingService.embed(textOf(pool.get(i)));
                if (e != null) cos = 0.5 * cos + 0.5 * embeddingService.cosine(candEmb, e);
            }
            double sim = Math.min(1.0, cos + boost(candidate, pool.get(i)));
            if (sim >= THRESHOLD) matches.add(new Match(pool.get(i), sim));
        }
        matches.sort((x, y) -> Double.compare(y.similarity(), x.similarity()));
        return matches.size() > 4 ? matches.subList(0, 4) : matches;
    }
}
