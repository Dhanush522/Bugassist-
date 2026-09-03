package dev.bugassist.service;

import dev.bugassist.domain.Bug;
import dev.bugassist.domain.BugStatus;
import dev.bugassist.repository.BugRepository;
import org.springframework.stereotype.Service;

import java.util.*;

// Finds likely duplicate bugs using TF-IDF + cosine similarity (see NlpSupport) instead of
// plain word overlap, so distinctive words like "timeout" count more than filler words.
// Small bonus added when two reports share a project or category.
// Essential 12: rule-based triage engine (the duplicate-detection part)
// Optional (stretch): blends in embedding similarity / pgvector shortlist when those are on
@Service
public class DuplicateDetectionService {

    // below this similarity score, don't bother flagging it as a possible duplicate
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

    // shared project/category bonus, used by both findDuplicates and the single-pair check
    private double boost(Bug a, Bug b) {
        double boost = 0;
        if (a.getProject() != null && b.getProject() != null
                && Objects.equals(a.getProject().getId(), b.getProject().getId())) boost += 0.06;
        if (a.getCategory() != null && a.getCategory().equals(b.getCategory())) boost += 0.05;
        return boost;
    }

    // similarity between just two bugs, IDF built over only this pair - used by the contrastive engine
    public double similarity(Bug candidate, Bug other) {
        List<String> ca = nlp.tokenize(textOf(candidate));
        List<String> ob = nlp.tokenize(textOf(other));
        Map<String, Double> idf = nlp.buildIdf(List.of(ca, ob));
        double cos = nlp.cosine(nlp.tfidf(ca, idf), nlp.tfidf(ob, idf));
        // blend in embedding cosine similarity too, if that's turned on
        if (embeddingService.isEnabled()) {
            float[] ea = embeddingService.embed(textOf(candidate));
            float[] eb = embeddingService.embed(textOf(other));
            if (ea != null && eb != null) cos = 0.5 * cos + 0.5 * embeddingService.cosine(ea, eb);
        }
        return Math.min(1.0, cos + boost(candidate, other));
    }

    // finds likely duplicates for a candidate bug, building the TF-IDF space over the corpus.
    // Only ever looks inside the candidate's OWN project - a reporter (or anyone) should never
    // be shown a duplicate from a project they aren't part of. No project => nothing to compare.
    // Essential 12: duplicate detection. Extra: the project-only scoping bit
    public List<Match> findDuplicates(Bug candidate) {
        String excludeId = candidate.getId() == null ? "__none__" : candidate.getId();
        if (candidate.getProject() == null || candidate.getProject().getId() == null) return List.of();
        String projectId = candidate.getProject().getId();
        List<Bug> pool = new ArrayList<>();
        for (Bug b : bugRepo.findDuplicateCandidatesInProject(excludeId, projectId)) {
            if (b.getStatus() != BugStatus.DUPLICATE) pool.add(b);
        }
        if (pool.isEmpty()) return List.of();

        // if pgvector's on, shortlist the nearest candidates first before the TF-IDF rerank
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

        // build the corpus out of every candidate plus the new report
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
