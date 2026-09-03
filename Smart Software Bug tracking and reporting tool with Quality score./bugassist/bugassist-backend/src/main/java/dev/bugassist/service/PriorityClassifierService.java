package dev.bugassist.service;

import dev.bugassist.domain.Priority;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.*;

// Naive Bayes priority classifier trained on a labelled dataset, written from scratch
// so there's no ML library dependency. Precision/recall checked in PriorityEvaluationTest.
// Sits alongside the rule engine as the data-driven alternative - rules stay the default.
// Optional (stretch): ML / advanced text analysis (Naive-Bayes priority classifier)
@Service
public class PriorityClassifierService {

    private static final Logger log = LoggerFactory.getLogger(PriorityClassifierService.class);

    private final NlpSupport nlp;

    // --- learned model ---
    private final Map<Priority, Double> logPrior = new EnumMap<>(Priority.class);
    private final Map<Priority, Map<String, Integer>> tokenCounts = new EnumMap<>(Priority.class);
    private final Map<Priority, Integer> classTokenTotal = new EnumMap<>(Priority.class);
    private final Set<String> vocab = new HashSet<>();
    private volatile boolean trained = false;

    public PriorityClassifierService(NlpSupport nlp) { this.nlp = nlp; }

    public record Example(String text, Priority label) { }
    public record Prediction(Priority label, double confidence) { }

    public boolean isTrained() { return trained; }

    // trains on the bundled dataset at startup, just skips it quietly if the file's missing
    @PostConstruct
    void init() {
        try (InputStream in = getClass().getClassLoader().getResourceAsStream("eval/priorities.psv")) {
            if (in == null) return;
            train(parse(readLines(in)));
            log.info("Priority NB classifier trained on {} vocab terms.", vocab.size());
        } catch (Exception e) {
            log.warn("Priority classifier training skipped: {}", e.getMessage());
        }
    }

    // fits the NB model with add-one smoothing
    public void train(List<Example> examples) {
        logPrior.clear(); tokenCounts.clear(); classTokenTotal.clear(); vocab.clear();
        Map<Priority, Integer> docCount = new EnumMap<>(Priority.class);
        for (Priority p : Priority.values()) {
            tokenCounts.put(p, new HashMap<>());
            classTokenTotal.put(p, 0);
            docCount.put(p, 0);
        }
        for (Example ex : examples) {
            docCount.merge(ex.label(), 1, Integer::sum);
            for (String t : nlp.tokenize(ex.text())) {
                vocab.add(t);
                tokenCounts.get(ex.label()).merge(t, 1, Integer::sum);
                classTokenTotal.merge(ex.label(), 1, Integer::sum);
            }
        }
        int total = examples.size();
        for (Priority p : Priority.values()) {
            int dc = docCount.get(p);
            logPrior.put(p, Math.log((dc + 1.0) / (total + Priority.values().length)));
        }
        trained = !examples.isEmpty();
    }

    // Optional (stretch): predicts a priority, confidence comes from a softmax over the class scores
    public Prediction predict(String text) {
        if (!trained) return new Prediction(Priority.LOW, 0);
        List<String> tokens = nlp.tokenize(text);
        int v = vocab.size();
        Map<Priority, Double> score = new EnumMap<>(Priority.class);
        double best = Double.NEGATIVE_INFINITY;
        for (Priority p : Priority.values()) {
            double s = logPrior.get(p);
            int denom = classTokenTotal.get(p) + v;
            Map<String, Integer> counts = tokenCounts.get(p);
            for (String t : tokens) {
                if (!vocab.contains(t)) continue;
                s += Math.log((counts.getOrDefault(t, 0) + 1.0) / denom);
            }
            score.put(p, s);
            best = Math.max(best, s);
        }
        // softmax for a comparable confidence
        double sum = 0;
        for (Priority p : Priority.values()) sum += Math.exp(score.get(p) - best);
        Priority argmax = Priority.LOW; double top = Double.NEGATIVE_INFINITY;
        for (Priority p : Priority.values()) if (score.get(p) > top) { top = score.get(p); argmax = p; }
        double confidence = Math.exp(score.get(argmax) - best) / sum;
        return new Prediction(argmax, confidence);
    }

    // --- dataset helpers (shared with the evaluation test) ---
    public static List<String> readLines(InputStream in) throws Exception {
        List<String> lines = new ArrayList<>();
        try (BufferedReader br = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            String l;
            while ((l = br.readLine()) != null) lines.add(l);
        }
        return lines;
    }

    public static List<Example> parse(List<String> lines) {
        List<Example> out = new ArrayList<>();
        for (String line : lines) {
            if (line.isBlank() || line.startsWith("#")) continue;
            String[] p = line.split("\\|", 2);
            if (p.length < 2) continue;
            try {
                out.add(new Example(p[0].trim(), Priority.valueOf(p[1].trim().toUpperCase())));
            } catch (IllegalArgumentException ignored) { /* skip bad label */ }
        }
        return out;
    }
}
