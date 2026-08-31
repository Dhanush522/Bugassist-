package dev.bugassist.service;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

// Tests for NlpSupport's pipeline: normalise, tokenise, drop stop-words, lemmatise, TF-IDF, cosine.
class NlpSupportTest {

    private final NlpSupport nlp = new NlpSupport();

    // ---- tokenisation --------------------------------------------------------

    @Test
    @DisplayName("tokenize lowercases, strips punctuation and drops stop-words")
    void tokenizeNormalises() {
        List<String> toks = nlp.tokenize("The Login FAILED!! Again, badly.");
        assertTrue(toks.contains("login"), "kept content word, lowercased");
        assertTrue(toks.contains("fail"), "'failed' lemmatised to 'fail'");
        assertFalse(toks.contains("the"), "stop-word removed");
        assertFalse(toks.contains("again"), "stop-word removed");
        assertFalse(toks.toString().contains("!"), "punctuation stripped");
    }

    @ParameterizedTest(name = "\"{0}\" -> no tokens")
    @DisplayName("Pure stop-word / short-token text yields no tokens")
    @ValueSource(strings = { "the and or with", "it is to of", "a an at on" })
    void stopWordOnlyTextIsEmpty(String text) {
        assertTrue(nlp.tokenize(text).isEmpty());
    }

    @Test
    @DisplayName("Null and blank input tokenise to an empty list")
    void nullAndBlankTokenise() {
        assertTrue(nlp.tokenize(null).isEmpty());
        assertTrue(nlp.tokenize("   ").isEmpty());
    }

    @ParameterizedTest(name = "lemmatize({0}) = {1}")
    @DisplayName("The rule-based lemmatiser collapses common inflections")
    @CsvSource({
        "fails,fail",
        "failed,fail",
        "failing,fail",
        "running,run",
        "stopped,stop",
        "tries,try",
        "retries,retry",
        "boxes,box",
        "crashes,crash",
        "loaded,load",
        "errors,error"
    })
    void lemmatiseInflections(String input, String expected) {
        assertEquals(expected, nlp.lemmatize(input));
    }

    // ---- IDF -----------------------------------------------------------------

    private List<List<String>> corpus() {
        return List.of(
            List.of("login", "fail"),
            List.of("login", "crash"),
            List.of("login", "corrupt")
        );
    }

    @Test
    @DisplayName("buildIdf downweights corpus-wide terms and is always positive")
    void buildIdfDownweightsCommonTerms() {
        Map<String, Double> idf = nlp.buildIdf(corpus());
        assertTrue(idf.get("login") < idf.get("corrupt"),
                "term in every document has lower idf than a rare term");
        assertTrue(idf.values().stream().allMatch(v -> v > 0), "smoothed idf stays positive");
        // login appears in all 3 of 3 docs: ln((3+1)/(3+1)) + 1 = 1.0
        assertEquals(1.0, idf.get("login"), 1e-9);
    }

    @Test
    @DisplayName("tfidf gives a rarer term a larger weight than a common one")
    void tfidfDownweightsCommonTerms() {
        Map<String, Double> idf = nlp.buildIdf(corpus());
        Map<String, Double> vec = nlp.tfidf(List.of("login", "corrupt"), idf);
        assertTrue(vec.get("corrupt") > vec.get("login"),
                "rare term outweighs the corpus-wide term after weighting");
    }

    // ---- cosine --------------------------------------------------------------

    @Test
    @DisplayName("cosine of a vector with itself is 1")
    void cosineOfIdenticalVectorsIsOne() {
        Map<String, Double> idf = nlp.buildIdf(corpus());
        Map<String, Double> v = nlp.tfidf(List.of("login", "corrupt"), idf);
        assertEquals(1.0, nlp.cosine(v, v), 1e-9);
    }

    @Test
    @DisplayName("cosine of vectors sharing no terms is 0")
    void cosineOfOrthogonalVectorsIsZero() {
        Map<String, Double> idf = nlp.buildIdf(corpus());
        Map<String, Double> a = nlp.tfidf(List.of("login", "fail"), idf);
        Map<String, Double> b = nlp.tfidf(List.of("crash", "corrupt"), idf);
        assertEquals(0.0, nlp.cosine(a, b), 1e-9);
    }

    @Test
    @DisplayName("cosine with an empty vector is 0")
    void cosineWithEmptyVectorIsZero() {
        Map<String, Double> idf = nlp.buildIdf(corpus());
        Map<String, Double> a = nlp.tfidf(List.of("login"), idf);
        Map<String, Double> empty = nlp.tfidf(List.of(), idf);
        assertTrue(empty.isEmpty());
        assertEquals(0.0, nlp.cosine(a, empty), 1e-9);
    }

    @Test
    @DisplayName("Partial overlap yields a cosine strictly between 0 and 1")
    void cosinePartialOverlapIsBetween() {
        Map<String, Double> idf = nlp.buildIdf(corpus());
        Map<String, Double> a = nlp.tfidf(List.of("login", "fail"), idf);
        Map<String, Double> b = nlp.tfidf(List.of("login", "crash"), idf);
        double c = nlp.cosine(a, b);
        assertTrue(c > 0.0 && c < 1.0, "shared 'login' only -> 0 < cos < 1, was " + c);
    }
}
