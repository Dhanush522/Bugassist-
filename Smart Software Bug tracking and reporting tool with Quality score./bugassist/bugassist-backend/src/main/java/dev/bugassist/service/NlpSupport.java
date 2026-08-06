package dev.bugassist.service;

import org.springframework.stereotype.Service;

import java.util.*;

/**
 * Lightweight, dependency-free NLP toolkit shared by the duplicate and
 * contrastive triage engines.
 *
 * <p>It implements the classical Information-Retrieval pipeline described in the
 * dissertation: normalise &rarr; tokenise &rarr; stop-word removal &rarr;
 * lightweight lemmatisation &rarr; TF&ndash;IDF term weighting &rarr; cosine
 * similarity. Everything is deterministic and explainable (no external service,
 * no model weights), which is exactly why it is defensible for grounded triage:
 * every number can be traced back to the input text.</p>
 */
@Service
public class NlpSupport {

    /** Common English + bug-report boilerplate words that carry little signal. */
    private static final Set<String> STOP = Set.of(
        "the","a","an","is","are","was","were","be","been","being","to","of","in","on",
        "at","for","and","or","but","with","when","while","this","that","it","its","as",
        "by","from","not","no","i","we","you","he","she","they","them","then","than","so",
        "if","into","out","up","down","over","under","again","there","here","all","any",
        "can","cannot","will","would","should","could","do","does","did","done","have",
        "has","had","my","me","our","your","their","his","her","also","just","get","got",
        "bug","issue","problem","report","reported","reporting","app","application","page",
        "screen","user","users","time","see","seen","show","shows","showing");

    /* ----------------------------------------------------------------------
     * Tokenisation + lemmatisation
     * -------------------------------------------------------------------- */

    /** Normalise and split a piece of text into lemmatised, stop-word-filtered tokens. */
    public List<String> tokenize(String text) {
        List<String> out = new ArrayList<>();
        if (text == null) return out;
        for (String raw : text.toLowerCase().replaceAll("[^a-z0-9\\s]", " ").split("\\s+")) {
            if (raw.length() < 3 || STOP.contains(raw)) continue;
            String lemma = lemmatize(raw);
            if (lemma.length() >= 3 && !STOP.contains(lemma)) out.add(lemma);
        }
        return out;
    }

    /**
     * Very small rule-based lemmatiser (a cut-down Porter stemmer). It collapses
     * the most common inflections so "fails / failed / failing" map to one term.
     * Deliberately conservative to avoid over-stemming distinctive words.
     */
    public String lemmatize(String w) {
        if (w.length() > 4 && w.endsWith("ies")) return w.substring(0, w.length() - 3) + "y";
        if (w.length() > 5 && w.endsWith("ing")) return trimDouble(w.substring(0, w.length() - 3));
        if (w.length() > 4 && w.endsWith("ed"))  return trimDouble(w.substring(0, w.length() - 2));
        if (w.length() > 4 && w.endsWith("es") && !w.endsWith("sses")) return w.substring(0, w.length() - 2);
        if (w.length() > 3 && w.endsWith("s") && !w.endsWith("ss")) return w.substring(0, w.length() - 1);
        return w;
    }

    /** Undo an accidental doubled final consonant left by suffix removal (e.g. "stopp" -> "stop"). */
    private static String trimDouble(String w) {
        int n = w.length();
        if (n > 2 && w.charAt(n - 1) == w.charAt(n - 2) && "bdglmnprt".indexOf(w.charAt(n - 1)) >= 0) {
            return w.substring(0, n - 1);
        }
        return w;
    }

    /* ----------------------------------------------------------------------
     * TF-IDF vectorisation + cosine similarity
     * -------------------------------------------------------------------- */

    /**
     * Build an inverse-document-frequency map over a corpus of token lists.
     * idf(t) = ln( (N + 1) / (df(t) + 1) ) + 1   (smoothed, always positive).
     */
    public Map<String, Double> buildIdf(List<List<String>> corpus) {
        Map<String, Integer> df = new HashMap<>();
        for (List<String> doc : corpus) {
            for (String term : new HashSet<>(doc)) df.merge(term, 1, Integer::sum);
        }
        int n = corpus.size();
        Map<String, Double> idf = new HashMap<>();
        for (var e : df.entrySet()) {
            idf.put(e.getKey(), Math.log((n + 1.0) / (e.getValue() + 1.0)) + 1.0);
        }
        return idf;
    }

    /** Turn a token list into an L2-normalised TF-IDF vector using the supplied IDF map. */
    public Map<String, Double> tfidf(List<String> tokens, Map<String, Double> idf) {
        if (tokens.isEmpty()) return Map.of();
        Map<String, Integer> tf = new HashMap<>();
        for (String t : tokens) tf.merge(t, 1, Integer::sum);
        Map<String, Double> vec = new HashMap<>();
        double norm = 0;
        for (var e : tf.entrySet()) {
            double w = (1 + Math.log(e.getValue())) * idf.getOrDefault(e.getKey(), 1.0);
            vec.put(e.getKey(), w);
            norm += w * w;
        }
        double len = Math.sqrt(norm);
        if (len > 0) vec.replaceAll((k, v) -> v / len);
        return vec;
    }

    /** Cosine similarity of two L2-normalised sparse vectors (0..1). */
    public double cosine(Map<String, Double> a, Map<String, Double> b) {
        if (a.isEmpty() || b.isEmpty()) return 0;
        // iterate the smaller map for efficiency
        Map<String, Double> small = a.size() <= b.size() ? a : b;
        Map<String, Double> large = small == a ? b : a;
        double dot = 0;
        for (var e : small.entrySet()) {
            Double o = large.get(e.getKey());
            if (o != null) dot += e.getValue() * o;
        }
        return Math.max(0, Math.min(1, dot));
    }

    /* ----------------------------------------------------------------------
     * Explainability helpers (shared vs distinctive terms)
     * -------------------------------------------------------------------- */

    /** Top-weighted terms that appear in BOTH vectors, highest combined weight first. */
    public List<String> sharedTerms(Map<String, Double> a, Map<String, Double> b, int limit) {
        List<Map.Entry<String, Double>> shared = new ArrayList<>();
        for (var e : a.entrySet()) {
            Double o = b.get(e.getKey());
            if (o != null) shared.add(Map.entry(e.getKey(), e.getValue() + o));
        }
        shared.sort((x, y) -> Double.compare(y.getValue(), x.getValue()));
        List<String> out = new ArrayList<>();
        for (int i = 0; i < Math.min(limit, shared.size()); i++) out.add(shared.get(i).getKey());
        return out;
    }

    /** Top-weighted terms present in {@code a} but absent (or negligible) in {@code b}. */
    public List<String> distinctiveTerms(Map<String, Double> a, Map<String, Double> b, int limit) {
        List<Map.Entry<String, Double>> only = new ArrayList<>();
        for (var e : a.entrySet()) {
            if (!b.containsKey(e.getKey())) only.add(e);
        }
        only.sort((x, y) -> Double.compare(y.getValue(), x.getValue()));
        List<String> out = new ArrayList<>();
        for (int i = 0; i < Math.min(limit, only.size()); i++) out.add(only.get(i).getKey());
        return out;
    }

    /** True when the token appears anywhere in the given text (lemma-aware). */
    public boolean containsAny(String text, Collection<String> keywords) {
        if (text == null || text.isBlank()) return false;
        Set<String> toks = new HashSet<>(tokenize(text));
        String lower = text.toLowerCase();
        for (String kw : keywords) {
            String k = kw.toLowerCase();
            if (k.contains(" ")) {                     // phrase match on raw text
                if (lower.contains(k)) return true;
            } else if (toks.contains(lemmatize(k))) {  // token match on lemmas
                return true;
            }
        }
        return false;
    }
}
