package dev.bugassist.service;

import dev.bugassist.domain.*;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for the new NLP / advanced-triage engines. Like {@link RuleEngineTest}
 * these run without Spring or a database, exercising the pure logic directly — so
 * the results are reproducible and citable in the evaluation chapter.
 */
class AdvancedTriageTest {

    private final NlpSupport nlp = new NlpSupport();
    private final InterviewService interview = new InterviewService(nlp);
    private final PriorityClassificationService priority = new PriorityClassificationService();

    // ---- NLP: TF-IDF + cosine ----

    @Test
    void lemmatiserCollapsesInflections() {
        assertEquals(nlp.lemmatize("failing"), nlp.lemmatize("failed"));
        assertEquals(nlp.lemmatize("payments"), nlp.lemmatize("payment"));
    }

    @Test
    void cosineIsHighForSimilarTextAndLowForUnrelated() {
        List<String> a = nlp.tokenize("Checkout fails with 500 error when paying by card");
        List<String> b = nlp.tokenize("Payment card checkout returns a 500 server error");
        List<String> c = nlp.tokenize("Profile avatar image is blurry on the settings page");
        Map<String, Double> idf = nlp.buildIdf(List.of(a, b, c));
        double sameTopic = nlp.cosine(nlp.tfidf(a, idf), nlp.tfidf(b, idf));
        double diffTopic = nlp.cosine(nlp.tfidf(a, idf), nlp.tfidf(c, idf));
        assertTrue(sameTopic > diffTopic, "related reports must score above unrelated ones");
        assertTrue(sameTopic > 0.15, "the two payment reports should have real overlap");
    }

    // ---- Adaptive interview ----

    @Test
    void interviewAsksPaymentQuestionsEvenWhenFieldsAreFilled() {
        Bug b = new Bug();
        b.setTitle("Checkout fails on card payment");
        b.setDescription("Paying by card at checkout shows an error and the order is not created.");
        b.setSteps("1. add item\n2. pay\n3. error");
        b.setExpected("Order confirmed");
        b.setActual("Error shown");
        b.setCategory("Payments");
        var qs = interview.interview(b);
        assertFalse(qs.isEmpty(), "a payment report should trigger follow-up questions");
        assertTrue(qs.stream().anyMatch(q -> q.topic().equals("money-moved")),
                "the 'did money leave the account' question is the key payment gap");
        assertTrue(qs.size() <= 4, "the interview must stay short");
    }

    @Test
    void interviewSkipsAlreadyAnsweredTopics() {
        Bug b = new Bug();
        b.setTitle("Payment failed");
        b.setDescription("The debit card was charged and money left the account, "
                + "transaction id TXN-99 was shown, charged twice as a duplicate charge.");
        b.setCategory("Payments");
        var topics = interview.interview(b).stream().map(q -> q.topic()).toList();
        assertFalse(topics.contains("money-moved"), "already stated the money left the account");
        assertFalse(topics.contains("transaction-id"), "transaction id already provided");
    }

    // ---- Priority de-inflation ----

    @Test
    void deinflationFlagsOverclaimedSeverity() {
        Bug b = new Bug();
        b.setTitle("Tooltip wording is slightly off");
        b.setDescription("A tooltip says 'colour' instead of 'color'.");
        b.setCategory("UI/Frontend");
        b.setSeverity(Severity.BLOCKER);       // reporter over-claims
        b.setFrequency(Frequency.RARELY);
        var di = priority.deinflation(b);
        assertTrue(di.inflated(), "Blocker severity with weak grounded signals should flag inflation");
    }

    @Test
    void deinflationAcceptsGroundedSeverity() {
        Bug b = new Bug();
        b.setTitle("Card payments always crash checkout with data loss");
        b.setDescription("Every payment attempt crashes and causes data loss for the order.");
        b.setCategory("Payments");
        b.setSeverity(Severity.BLOCKER);
        b.setFrequency(Frequency.ALWAYS);
        var di = priority.deinflation(b);
        assertFalse(di.inflated(), "a genuinely severe, frequent, sensitive bug is not inflated");
    }
}
