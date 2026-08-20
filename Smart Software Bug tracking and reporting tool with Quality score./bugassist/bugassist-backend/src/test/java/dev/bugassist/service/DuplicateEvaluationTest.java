package dev.bugassist.service;

import org.junit.jupiter.api.Test;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Dataset-based evaluation of the duplicate-detection engine — the kind of
 * quantitative result neither competitor reports for their shipped system.
 *
 * <p>It loads a labelled set of bug reports (reports sharing a group id are true
 * duplicates), then measures the NLP <strong>TF&ndash;IDF + cosine</strong>
 * similarity against a plain <strong>token-Jaccard</strong> baseline, sweeping
 * the decision threshold and reporting precision / recall / F1. The printed
 * numbers and the TF-IDF-vs-Jaccard comparison drop straight into the
 * evaluation chapter. Point it at a public corpus with
 * {@code -Deval.dataset=/path/to/file.psv}.</p>
 */
class DuplicateEvaluationTest {

    private final NlpSupport nlp = new NlpSupport();

    private record Report(String id, String group, List<String> tokens) { }
    private record Metric(double threshold, double precision, double recall, double f1) { }

    @Test
    void tfidfCosineBeatsJaccardBaselineOnLabelledData() throws Exception {
        List<Report> reports = load();
        assertTrue(reports.size() >= 10, "need a reasonable evaluation set");

        long truePairs = 0;
        for (int i = 0; i < reports.size(); i++)
            for (int j = i + 1; j < reports.size(); j++)
                if (reports.get(i).group().equals(reports.get(j).group())) truePairs++;
        assertTrue(truePairs > 0, "dataset must contain some true duplicate pairs");

        // Pre-compute vectors (TF-IDF) and token sets (Jaccard).
        Map<String, Double> idf = nlp.buildIdf(reports.stream().map(Report::tokens).toList());
        List<Map<String, Double>> tfidf = reports.stream().map(r -> nlp.tfidf(r.tokens(), idf)).toList();
        List<Set<String>> sets = reports.stream().<Set<String>>map(r -> new HashSet<>(r.tokens())).toList();

        Metric tfidfBest = sweep(reports, (i, j) -> nlp.cosine(tfidf.get(i), tfidf.get(j)));
        Metric jaccardBest = sweep(reports, (i, j) -> jaccard(sets.get(i), sets.get(j)));

        System.out.println("\n================ Duplicate-detection evaluation ================");
        System.out.printf("Reports: %d   |   true duplicate pairs: %d   |   total pairs: %d%n",
                reports.size(), truePairs, reports.size() * (reports.size() - 1) / 2);
        System.out.println("Method        best-threshold   precision   recall     F1");
        System.out.printf("TF-IDF+cosine     %.3f          %.3f      %.3f    %.3f%n",
                tfidfBest.threshold(), tfidfBest.precision(), tfidfBest.recall(), tfidfBest.f1());
        System.out.printf("Jaccard (base)    %.3f          %.3f      %.3f    %.3f%n",
                jaccardBest.threshold(), jaccardBest.precision(), jaccardBest.recall(), jaccardBest.f1());
        System.out.printf("F1 improvement:   %+.1f%%%n",
                100.0 * (tfidfBest.f1() - jaccardBest.f1()) / Math.max(1e-9, jaccardBest.f1()));
        System.out.println("===============================================================\n");

        // The NLP method should be at least as good as the naive baseline, and usable.
        assertTrue(tfidfBest.f1() >= jaccardBest.f1() - 1e-6,
                "TF-IDF + cosine should match or beat the Jaccard baseline");
        assertTrue(tfidfBest.f1() >= 0.5, "TF-IDF F1 should be reasonable on the labelled set");
    }

    /** Sweep thresholds and return the operating point with the best F1. */
    private Metric sweep(List<Report> reports, Similarity sim) {
        Metric best = new Metric(0, 0, 0, -1);
        for (double t = 0.05; t <= 0.60; t += 0.025) {
            long tp = 0, fp = 0, fn = 0;
            for (int i = 0; i < reports.size(); i++) {
                for (int j = i + 1; j < reports.size(); j++) {
                    boolean actual = reports.get(i).group().equals(reports.get(j).group());
                    boolean predicted = sim.between(i, j) >= t;
                    if (predicted && actual) tp++;
                    else if (predicted) fp++;
                    else if (actual) fn++;
                }
            }
            double precision = tp + fp == 0 ? 0 : tp / (double) (tp + fp);
            double recall = tp + fn == 0 ? 0 : tp / (double) (tp + fn);
            double f1 = precision + recall == 0 ? 0 : 2 * precision * recall / (precision + recall);
            if (f1 > best.f1()) best = new Metric(t, precision, recall, f1);
        }
        return best;
    }

    private interface Similarity { double between(int i, int j); }

    private static double jaccard(Set<String> a, Set<String> b) {
        if (a.isEmpty() || b.isEmpty()) return 0;
        int inter = 0;
        for (String t : a) if (b.contains(t)) inter++;
        return inter / (double) (a.size() + b.size() - inter);
    }

    private List<Report> load() throws Exception {
        String external = System.getProperty("eval.dataset");
        List<String> lines;
        if (external != null && !external.isBlank()) {
            lines = Files.readAllLines(Path.of(external), StandardCharsets.UTF_8);
        } else {
            try (InputStream in = getClass().getClassLoader().getResourceAsStream("eval/duplicates.psv")) {
                assertNotNull(in, "bundled evaluation dataset not found on classpath");
                lines = new ArrayList<>();
                try (BufferedReader br = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
                    String l;
                    while ((l = br.readLine()) != null) lines.add(l);
                }
            }
        }
        List<Report> out = new ArrayList<>();
        for (String line : lines) {
            if (line.isBlank() || line.startsWith("#")) continue;
            String[] p = line.split("\\|", 4);
            if (p.length < 4) continue;
            List<String> tokens = nlp.tokenize(p[2] + " " + p[3]);   // title + description
            out.add(new Report(p[0].trim(), p[1].trim(), tokens));
        }
        return out;
    }
}
