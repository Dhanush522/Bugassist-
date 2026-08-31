package dev.bugassist.service;

import dev.bugassist.domain.Priority;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.InputStream;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

// Tests for the Naive Bayes PriorityClassifierService - built with a real NlpSupport
// (no Spring context) and trained on either a small hand-built list or the bundled dataset.
class PriorityClassifierServiceTest {

    private PriorityClassifierService classifier;

    @BeforeEach
    void setUp() {
        classifier = new PriorityClassifierService(new NlpSupport());
    }

    private List<PriorityClassifierService.Example> bundledDataset() throws Exception {
        try (InputStream in = getClass().getClassLoader().getResourceAsStream("eval/priorities.psv")) {
            assertNotNull(in, "bundled dataset eval/priorities.psv must be on the classpath");
            return PriorityClassifierService.parse(PriorityClassifierService.readLines(in));
        }
    }

    // --- training lifecycle ---------------------------------------------

    @Test
    @DisplayName("A freshly constructed classifier is not trained")
    void notTrainedBeforeTraining() {
        assertFalse(classifier.isTrained());
    }

    @Test
    @DisplayName("An untrained classifier predicts LOW with zero confidence")
    void untrainedPredictsLowZero() {
        PriorityClassifierService.Prediction p = classifier.predict("anything at all");
        assertEquals(Priority.LOW, p.label());
        assertEquals(0.0, p.confidence(), 1e-9);
    }

    @Test
    @DisplayName("Training on a non-empty dataset flips isTrained to true")
    void trainedAfterTraining() throws Exception {
        classifier.train(bundledDataset());
        assertTrue(classifier.isTrained());
    }

    @Test
    @DisplayName("Training on an empty list leaves the classifier untrained")
    void emptyTrainingLeavesUntrained() {
        classifier.train(List.of());
        assertFalse(classifier.isTrained());
    }

    @Test
    @DisplayName("The bundled dataset parses into many labelled examples")
    void bundledDatasetParses() throws Exception {
        List<PriorityClassifierService.Example> data = bundledDataset();
        assertTrue(data.size() >= 30, "expected a sizeable dataset, got " + data.size());
        assertTrue(data.stream().allMatch(e -> e.label() != null));
    }

    // --- predictions -----------------------------------------------------

    @ParameterizedTest(name = "predict returns a valid priority and unit-range confidence: \"{0}\"")
    @ValueSource(strings = {
            "Customers are charged twice on a single checkout",
            "Product image overlaps the price label on mobile",
            "Typo in the confirmation message wording",
            "Login rejects the correct password after a reset",
            "The favicon does not update after rebranding"
    })
    @DisplayName("Every prediction has a valid Priority label and confidence in 0..1")
    void predictionIsValid(String text) throws Exception {
        classifier.train(bundledDataset());
        PriorityClassifierService.Prediction p = classifier.predict(text);
        assertNotNull(p.label());
        assertTrue(List.of(Priority.values()).contains(p.label()));
        assertTrue(p.confidence() >= 0.0 && p.confidence() <= 1.0,
                "confidence must be in [0,1], was " + p.confidence());
    }

    @Test
    @DisplayName("A clearly critical report leans to a high priority")
    void criticalTextLeansHigh() throws Exception {
        classifier.train(bundledDataset());
        PriorityClassifierService.Prediction p = classifier.predict(
                "Customers charged but no order created, payment gateway returns 500 on every card");
        assertTrue(p.label() == Priority.CRITICAL || p.label() == Priority.HIGH,
                "critical-sounding text should lean high, was " + p.label());
    }

    @Test
    @DisplayName("A clearly trivial report leans to a low priority")
    void trivialTextLeansLow() throws Exception {
        classifier.train(bundledDataset());
        PriorityClassifierService.Prediction p = classifier.predict(
                "Cosmetic: the button colour is slightly off brand and a bit blurry");
        assertTrue(p.label() == Priority.LOW || p.label() == Priority.MEDIUM,
                "trivial cosmetic text should lean low, was " + p.label());
    }

    @Test
    @DisplayName("Confidence is a proper probability (strictly positive) once trained")
    void confidenceIsPositiveWhenTrained() throws Exception {
        classifier.train(bundledDataset());
        PriorityClassifierService.Prediction p = classifier.predict(
                "Entire site is down and users cannot log in at all");
        assertTrue(p.confidence() > 0.0 && p.confidence() <= 1.0);
    }
}
