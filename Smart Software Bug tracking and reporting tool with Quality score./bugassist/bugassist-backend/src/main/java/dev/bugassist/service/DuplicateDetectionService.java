package dev.bugassist.service;

import dev.bugassist.domain.Bug;
import dev.bugassist.domain.BugStatus;
import dev.bugassist.repository.BugRepository;
import org.springframework.stereotype.Service;

import java.util.*;

/**
 * Rule Engine 2 — Duplicate detection (essential req #12).
 * Uses token Jaccard similarity over title + description, boosted when the
 * same project and/or category match. Threshold-based and fully explainable.
 * A simpler NLP-style approach is used deliberately (see report, ref [2]).
 */
@Service
public class DuplicateDetectionService {

    private static final Set<String> STOP = Set.of(
        "the","a","an","is","are","was","were","be","been","being","to","of","in","on",
        "at","for","and","or","but","with","when","while","this","that","it","its","as",
        "by","from","not","no","i","we","you","he","she","they");

    private static final double THRESHOLD = 0.24;

    private final BugRepository bugRepo;

    public DuplicateDetectionService(BugRepository bugRepo) { this.bugRepo = bugRepo; }

    public record Match(Bug bug, double similarity) { }

    private static Set<String> tokenize(String s) {
        Set<String> out = new HashSet<>();
        if (s == null) return out;
        for (String w : s.toLowerCase().replaceAll("[^a-z0-9\\s]", " ").split("\\s+")) {
            if (w.length() > 2 && !STOP.contains(w)) out.add(w);
        }
        return out;
    }

    private static double jaccard(Set<String> a, Set<String> b) {
        if (a.isEmpty() || b.isEmpty()) return 0;
        int inter = 0;
        for (String t : a) if (b.contains(t)) inter++;
        return inter / (double) (a.size() + b.size() - inter);
    }

    /** Compute similarity of a candidate bug against one existing bug (with boosts). */
    public double similarity(Bug candidate, Bug other) {
        Set<String> c = tokenize(candidate.getTitle() + " " + candidate.getDescription());
        Set<String> o = tokenize(other.getTitle() + " " + other.getDescription());
        double sim = jaccard(c, o);
        if (candidate.getProject() != null && other.getProject() != null
                && Objects.equals(candidate.getProject().getId(), other.getProject().getId())) sim += 0.06;
        if (candidate.getCategory() != null
                && candidate.getCategory().equals(other.getCategory())) sim += 0.05;
        return Math.min(sim, 1.0);
    }

    /** Find likely duplicates for a candidate (persisted or transient). */
    public List<Match> findDuplicates(Bug candidate) {
        String excludeId = candidate.getId() == null ? "__none__" : candidate.getId();
        List<Bug> pool = bugRepo.findDuplicateCandidates(excludeId);
        List<Match> matches = new ArrayList<>();
        for (Bug b : pool) {
            if (b.getStatus() == BugStatus.DUPLICATE) continue;
            double sim = similarity(candidate, b);
            if (sim >= THRESHOLD) matches.add(new Match(b, sim));
        }
        matches.sort((x, y) -> Double.compare(y.similarity(), x.similarity()));
        return matches.size() > 4 ? matches.subList(0, 4) : matches;
    }
}
