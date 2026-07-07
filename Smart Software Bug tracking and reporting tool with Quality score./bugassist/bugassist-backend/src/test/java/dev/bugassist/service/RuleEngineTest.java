package dev.bugassist.service;

import dev.bugassist.domain.*;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for the explainable rule engines. These need no Spring context or
 * database — they exercise the pure scoring/classification logic directly.
 */
class RuleEngineTest {

    private final QualityScoreService quality = new QualityScoreService();
    private final PriorityClassificationService priority = new PriorityClassificationService();
    private final MissingInfoService missing = new MissingInfoService();

    private Bug rich() {
        Bug b = new Bug();
        b.setTitle("Checkout fails with 500 error on card payment");
        b.setDescription("When paying with a Visa card the checkout page returns a 500 server error and the order is not created. Customers are charged.");
        b.setSteps("1. add item\n2. checkout\n3. pay\n4. see error");
        b.setExpected("Order is confirmed");
        b.setActual("500 error, no order");
        b.setBrowser("Chrome");
        b.setDevice("Desktop");
        b.setCategory("Payments");
        b.setSeverity(Severity.BLOCKER);
        b.setFrequency(Frequency.ALWAYS);
        b.setLogs("NullPointerException at PaymentService");
        b.getAttachments().add(new Attachment(b, "err.png", "/x", "image/png", 1000));
        return b;
    }

    @Test
    void richReportScoresHigh_poorReportScoresLow() {
        assertTrue(quality.score(rich()) >= 85, "complete report should score high");
        Bug poor = new Bug();
        poor.setTitle("bug");
        poor.setDescription("x");
        assertTrue(quality.score(poor) < 40, "empty report should score low");
    }

    @Test
    void qualityBreakdownIsExplainable() {
        var result = quality.evaluate(rich());
        assertEquals(result.earned(), result.max()); // all rules pass
        assertTrue(result.missing().isEmpty());
        assertFalse(result.passed().isEmpty());
    }

    @Test
    void securityBlockerIsHighOrCritical() {
        Bug b = new Bug();
        b.setTitle("Session token leaked in URL");
        b.setDescription("A security leak lets attackers hijack the session");
        b.setCategory("Security");
        b.setSeverity(Severity.BLOCKER);
        b.setFrequency(Frequency.SOMETIMES);
        Priority level = priority.classify(b).level();
        assertTrue(level == Priority.HIGH || level == Priority.CRITICAL);
    }

    @Test
    void trivialRareBugIsLow() {
        Bug b = new Bug();
        b.setTitle("Icon blurry");
        b.setDescription("icon blurry");
        b.setCategory("Mobile");
        b.setSeverity(Severity.TRIVIAL);
        b.setFrequency(Frequency.RARELY);
        assertEquals(Priority.LOW, priority.classify(b).level());
    }

    @Test
    void priorityReasonsAreProvided() {
        var result = priority.classify(rich());
        assertFalse(result.reasons().isEmpty(), "priority must explain itself");
    }

    @Test
    void missingRequiredFieldsAreDetected() {
        Bug b = new Bug();
        b.setDescription("has a description but no title");
        var miss = missing.missingRequired(b);
        assertTrue(miss.stream().anyMatch(f -> f.key().equals("title")));
        assertTrue(miss.stream().anyMatch(f -> f.key().equals("steps")));
    }
}
