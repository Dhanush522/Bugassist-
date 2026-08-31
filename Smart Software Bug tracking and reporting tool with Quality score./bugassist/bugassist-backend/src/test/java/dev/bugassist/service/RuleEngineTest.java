package dev.bugassist.service;

import dev.bugassist.domain.*;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

// Tests for the rule-based scoring/classification engines - pure logic, no Spring or DB.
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

    // a short general report can score high on the essentials alone, without steps/expected/actual/logs
    @Test
    void conciseGeneralReportScoresHighUnderGeneralRules() {
        Bug b = new Bug();
        b.setReportMode("GENERAL");
        b.setTitle("Login button does nothing on my phone");
        b.setDescription("When I tap the login button on my phone nothing happens and I cannot get in.");
        b.setCategory("Auth");
        b.setLogs("I also have a screenshot of the frozen screen.");   // a note counts as evidence

        var r = quality.evaluate(b);
        assertEquals(QualityScoreService.GENERAL, r.ruleset(), "a general report should use GENERAL rules");
        assertTrue(r.score() >= 85, "a concise general report should score high: " + r.score());
    }

    // same sparse report scores much lower under TECHNICAL rules than under GENERAL
    @Test
    void generalRulesAreLenientVersusTechnical() {
        Bug b = new Bug();
        b.setTitle("Login button does nothing on my phone");
        b.setDescription("When I tap the login button on my phone nothing happens and I cannot get in.");
        b.setCategory("Auth");
        b.setLogs("I also have a screenshot of the frozen screen.");

        b.setReportMode("GENERAL");
        var general = quality.evaluate(b);
        b.setReportMode("TECHNICAL");
        var technical = quality.evaluate(b);

        assertEquals(QualityScoreService.GENERAL, general.ruleset());
        assertEquals(QualityScoreService.TECHNICAL, technical.ruleset());
        assertTrue(general.score() > technical.score(),
                "the same sparse report should score higher under GENERAL than TECHNICAL rules: general="
                        + general.score() + " technical=" + technical.score());
    }

    // a fully filled-out technical report should score high; null reportMode defaults to TECHNICAL
    @Test
    void fullTechnicalReportScoresHighUnderTechnicalRules() {
        Bug genuine = new Bug();   // reportMode defaults to TECHNICAL
        genuine.setTitle("Checkout returns 500 on saved Visa card payment");
        genuine.setDescription("The checkout page returns an HTTP 500 whenever a customer pays with a "
                + "saved Visa card. The order record is never written to the database, yet the payment "
                + "gateway still captures the funds. Customers are charged for goods they never receive, "
                + "and support must issue manual refunds.");
        genuine.setSteps("1. Sign in as a returning customer\n2. Add any item to the basket\n"
                + "3. Proceed to checkout\n4. Choose a stored Visa card\n5. Confirm the payment");
        genuine.setExpected("The order should be persisted and a confirmation email sent to the buyer.");
        genuine.setActual("A 500 error page appears and no order row is created, although the card is charged.");
        genuine.setCategory("Payments");
        genuine.setLogs("java.lang.NullPointerException at PaymentService.capture(PaymentService.java:88)");

        var gr = quality.evaluate(genuine);
        assertEquals(QualityScoreService.TECHNICAL, gr.ruleset(), "a technical report should use TECHNICAL rules");
        assertTrue(gr.score() >= 85, "a complete technical report should score high: " + gr.score());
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
