package dev.bugassist.service;

import dev.bugassist.domain.Bug;
import org.springframework.stereotype.Service;

import java.util.*;

/**
 * Adaptive Reproducibility Interview (headline feature).
 *
 * <p>After a reporter finishes the form, this engine reads what they wrote,
 * works out the <em>category</em> of the bug, and asks only the follow-up
 * questions that matter for that category and are <em>not already answered</em>
 * in the text. A generic completeness score is blind to this: a payment report
 * can score 100% (every field filled) yet still be missing "did the money
 * actually leave the account?". This interview front-loads that missing
 * information at capture time, while the reporter still remembers.</p>
 *
 * <p>Design: rule-first and fully explainable. Each question is drawn from a
 * curated, category-specific bank derived from bug-reporting literature and
 * tester checklists; NLP keyword matching ({@link NlpSupport#containsAny})
 * decides which topics the reporter has already covered. An optional Spring AI
 * layer may later re-phrase these questions more naturally, but the <em>topics
 * asked</em> are always grounded here — so the bot can never ask a hallucinated
 * or irrelevant question.</p>
 */
@Service
public class InterviewService {

    /** Max questions asked, so the interview never feels like an interrogation. */
    private static final int MAX_QUESTIONS = 4;

    /** A question surfaced to the reporter. */
    public record Question(String topic, String question, int importance, String category) { }

    /** A returned answer from the reporter. */
    public record Answer(String topic, String question, String answer) { }

    /** Internal spec: a question plus the keywords whose presence means it's already answered. */
    private record Spec(String topic, String question, int importance, List<String> answeredKeywords) { }

    private final NlpSupport nlp;

    public InterviewService(NlpSupport nlp) { this.nlp = nlp; }

    // ---- curated, category-specific question banks ------------------------

    private static Spec q(String topic, String question, int importance, String... kws) {
        return new Spec(topic, question, importance, List.of(kws));
    }

    private static final Map<String, List<Spec>> BANKS = Map.ofEntries(
        Map.entry("Payments", List.of(
            q("money-moved", "Did the money actually leave the account, or was the charge only attempted?", 10, "money left", "charged", "debited", "deducted", "not charged", "no charge"),
            q("transaction-id", "Do you have a transaction or reference ID for the failed payment?", 8, "transaction id", "reference", "txn", "receipt"),
            q("payment-method", "Which payment method was used (debit card, credit card, wallet, etc.)?", 7, "debit", "credit", "card", "paypal", "wallet", "upi"),
            q("amount", "What was the amount and currency of the payment?", 6, "amount", "currency", "usd", "eur", "gbp", "price", "total"),
            q("double-charge", "Were you charged more than once, or did a duplicate charge appear?", 7, "twice", "double", "duplicate charge", "again", "multiple"),
            q("refund", "If it failed, did a refund or reversal appear afterwards?", 5, "refund", "reversal", "returned", "credited back")
        )),
        Map.entry("Authentication", List.of(
            q("exact-error", "What was the exact error message shown at the failing step?", 9, "error message", "says", "message", "code"),
            q("which-step", "Which step failed — login, sign-up, password reset, or 2FA?", 8, "login", "sign up", "signup", "register", "reset", "2fa", "otp"),
            q("session", "Were you unexpectedly logged out, or did the session behave oddly?", 6, "logged out", "session", "expired", "token"),
            q("account-state", "Is the account new, locked, or was it working before?", 6, "locked", "new account", "worked before", "used to work"),
            q("credentials-path", "Was a password reset or email verification link involved?", 5, "reset link", "verification", "email link", "confirm email")
        )),
        Map.entry("Security", List.of(
            q("what-exposed", "What information or action was exposed that should not have been?", 10, "exposed", "leak", "access", "data", "visible"),
            q("who-repro", "Can an ordinary (non-admin) user reproduce this?", 8, "any user", "logged out", "anonymous", "other user", "without login"),
            q("endpoint", "Which URL, endpoint or screen is affected?", 7, "url", "endpoint", "/api", "route", "page"),
            q("pii", "Does any personal or sensitive data appear to be involved?", 7, "personal", "pii", "email", "password", "card", "private")
        )),
        Map.entry("Database", List.of(
            q("loss-or-display", "Is data actually lost/corrupted, or does it just display incorrectly?", 9, "lost", "corrupt", "deleted", "missing data", "just display", "only shows"),
            q("scope", "Roughly how many records or which entities are affected?", 6, "records", "rows", "entries", "how many", "all", "one"),
            q("db-error", "Was there a database or constraint error message?", 7, "constraint", "sql", "foreign key", "duplicate key", "deadlock", "timeout")
        )),
        Map.entry("Performance", List.of(
            q("how-slow", "How long does the slow action take, and what is acceptable?", 9, "seconds", "minutes", "slow", "takes", "ms", "latency", "loads in"),
            q("when", "Does it happen always, or only under load / at certain times?", 7, "peak", "under load", "always slow", "sometimes slow", "busy", "morning"),
            q("symptom", "Is it a spinner, a timeout, or a frozen screen?", 6, "spinner", "timeout", "frozen", "hang", "loading", "unresponsive"),
            q("scale", "How much data was involved (list size, file size, users)?", 5, "rows", "records", "large", "size", "items", "big file")
        )),
        Map.entry("UI/Frontend", List.of(
            q("browser-version", "Which browser and version, and does it happen in another browser?", 7, "chrome", "firefox", "safari", "edge", "version", "another browser"),
            q("viewport", "What screen size or zoom — does it reproduce on mobile/desktop?", 6, "mobile", "desktop", "zoom", "resize", "responsive", "window"),
            q("console", "Are there any errors in the browser console?", 7, "console", "devtools", "error in console", "warning", "stack"),
            q("visual", "Can you attach a screenshot or describe exactly what looks wrong?", 6, "screenshot", "image", "looks", "overlap", "misaligned", "cut off")
        )),
        Map.entry("API/Backend", List.of(
            q("status-code", "What HTTP status code is returned (e.g. 400, 401, 500)?", 9, "400", "401", "403", "404", "500", "status code", "http"),
            q("endpoint", "Which endpoint/URL and method (GET/POST) is failing?", 8, "endpoint", "/api", "get ", "post ", "put ", "delete ", "url", "route"),
            q("payload", "What does the request and response body look like?", 7, "payload", "request body", "response", "json", "body"),
            q("consistency", "Is it consistent, or does it fail only sometimes?", 6, "always", "intermittent", "sometimes", "randomly", "every time")
        )),
        Map.entry("Mobile", List.of(
            q("os-version", "Which OS and version (iOS/Android)?", 8, "ios", "android", "version", "os"),
            q("device-model", "What device model is affected?", 7, "iphone", "samsung", "pixel", "model", "device"),
            q("app-version", "Which app/build version are you on?", 7, "app version", "build", "version", "release"),
            q("network", "Does it happen on Wi-Fi, mobile data, or both?", 5, "wifi", "wi-fi", "cellular", "mobile data", "offline", "network")
        ))
    );

    /** Universal follow-ups asked when the category bank is thin or unmatched. */
    private static final List<Spec> UNIVERSAL = List.of(
        q("frequency", "Does this happen every time, or only sometimes?", 6, "every time", "always", "sometimes", "intermittent", "once", "randomly"),
        q("first-seen", "When did you first notice this — after an update or change?", 5, "started", "after update", "since", "first noticed", "recently", "new"),
        q("workaround", "Is there any workaround, or does it block you completely?", 5, "workaround", "blocked", "cannot proceed", "stuck", "unusable"),
        q("impact", "Who or what is affected — just you, or many users?", 6, "all users", "everyone", "only me", "several", "customers", "team")
    );

    /**
     * Build the adaptive interview for a bug: category-appropriate questions
     * whose topic is not already covered by the report text, ranked by
     * importance and capped.
     */
    public List<Question> interview(Bug bug) {
        String category = resolveCategory(bug);
        String haystack = combinedText(bug);

        List<Spec> candidates = new ArrayList<>(BANKS.getOrDefault(category, List.of()));
        candidates.addAll(UNIVERSAL);

        List<Question> out = new ArrayList<>();
        Set<String> seenTopics = new HashSet<>();
        candidates.stream()
            .sorted((a, b) -> Integer.compare(b.importance(), a.importance()))
            .forEach(s -> {
                if (out.size() >= MAX_QUESTIONS) return;
                if (!seenTopics.add(s.topic())) return;
                if (nlp.containsAny(haystack, s.answeredKeywords())) return;   // already covered
                out.add(new Question(s.topic(), s.question(), s.importance(), category));
            });
        return out;
    }

    /** Format reporter answers into a report addendum that can be appended and re-scored. */
    public String formatAnswers(List<Answer> answers) {
        StringBuilder sb = new StringBuilder();
        sb.append("\n\n— Follow-up details (adaptive interview) —");
        for (Answer a : answers) {
            String ans = a.answer() == null ? "" : a.answer().trim();
            if (ans.isEmpty()) ans = "(reporter unsure)";
            sb.append("\nQ: ").append(a.question()).append("\nA: ").append(ans);
        }
        return sb.toString();
    }

    // ---- helpers ----------------------------------------------------------

    private String combinedText(Bug b) {
        return String.join(" ",
            nz(b.getTitle()), nz(b.getDescription()), nz(b.getSteps()),
            nz(b.getExpected()), nz(b.getActual()), nz(b.getLogs()));
    }

    /** Use the selected category, else infer from the text, else "General". */
    private String resolveCategory(Bug b) {
        String c = b.getCategory();
        if (c != null && BANKS.containsKey(c)) return c;
        String text = combinedText(b).toLowerCase();
        if (nlp.containsAny(text, List.of("payment", "charge", "card", "checkout", "refund", "invoice", "billing"))) return "Payments";
        if (nlp.containsAny(text, List.of("login", "log in", "signup", "sign up", "password", "auth", "token", "2fa", "otp", "session"))) return "Authentication";
        if (nlp.containsAny(text, List.of("breach", "leak", "exposed", "xss", "injection", "unauthorized", "permission"))) return "Security";
        if (nlp.containsAny(text, List.of("database", "sql", "record", "query", "constraint", "corrupt"))) return "Database";
        if (nlp.containsAny(text, List.of("slow", "timeout", "lag", "performance", "latency", "freeze", "hang"))) return "Performance";
        if (nlp.containsAny(text, List.of("api", "endpoint", "500", "404", "request", "response", "http"))) return "API/Backend";
        if (nlp.containsAny(text, List.of("ios", "android", "app crash", "mobile device", "phone"))) return "Mobile";
        if (nlp.containsAny(text, List.of("button", "layout", "css", "screen", "display", "render", "ui"))) return "UI/Frontend";
        return "General";
    }

    private static String nz(String s) { return s == null ? "" : s; }
}
