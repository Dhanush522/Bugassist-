package dev.bugassist.controller;

import dev.bugassist.service.AiTextService;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * "Bug Report Helper" chatbot endpoint. It answers questions about writing a
 * clearer bug report. When the optional LLM layer is enabled (Groq, free, via the
 * OpenAI-compatible Spring AI starter) it phrases a natural answer; otherwise it
 * falls back to a grounded, rule-based knowledge base. Either way it only guides —
 * it never edits the user's report or invents product details.
 */
@RestController
@RequestMapping("/api/assistant")
public class AssistantController {

    private final AiTextService aiTextService;

    public AssistantController(AiTextService aiTextService) {
        this.aiTextService = aiTextService;
    }

    public record HelpRequest(String question) { }
    public record HelpResponse(String answer, boolean aiGenerated) { }

    @PostMapping("/help")
    public HelpResponse help(@RequestBody HelpRequest req) {
        String question = req.question() == null ? "" : req.question();
        String fallback = knowledgeBaseAnswer(question);
        // LLM answer when enabled (Groq); grounded knowledge base otherwise.
        return new HelpResponse(aiTextService.assist(question, fallback), aiTextService.isEnabled());
    }

    /** Deterministic fallback: best-matching tip from a small curated knowledge base. */
    private String knowledgeBaseAnswer(String question) {
        String q = question.toLowerCase();
        record Tip(List<String> keys, String answer) { }
        List<Tip> kb = List.of(
            new Tip(List.of("step", "reproduce", "repro"),
                "List each action on its own numbered line, starting from a clean state (e.g. 1. Log in, 2. Open Orders, 3. Click Export, 4. See the error). Anyone should be able to follow them without guessing."),
            new Tip(List.of("expected", "actual", "result"),
                "Expected = what should happen if it worked; Actual = what really happened. The gap between them is the bug — keep each to one or two clear sentences."),
            new Tip(List.of("environment", "browser", "device", "os", "operating system"),
                "Include browser and version, device type, and OS. For backend issues add the environment (prod/staging) and any request IDs so a developer can reproduce on the right setup."),
            new Tip(List.of("screenshot", "attach", "evidence", "image", "video", "recording"),
                "Attach a screenshot or short recording of the problem — it removes ambiguity instantly. If there's a console or log error, paste that text too."),
            new Tip(List.of("quality", "score"),
                "Your quality score rewards a clear title, a detailed description, 2+ reproduction steps, expected & actual results, environment, category, severity, evidence and logs. The checklist on the form shows exactly what's still missing."),
            new Tip(List.of("severity", "priority"),
                "Severity is your view of the impact (Blocker/Major/Minor/Trivial); priority is worked out by the system from grounded signals. Pick the severity that matches real user impact and let the triage explain the priority."),
            new Tip(List.of("duplicate", "similar", "already"),
                "If a similar report may exist, that's fine — submit anyway. The system flags likely duplicates and explains why they're the same or different, so nothing is lost."),
            new Tip(List.of("title"),
                "Write a specific, one-line title that names the feature and the failure, e.g. 'Checkout returns 500 on card payment' — not just 'payment broken'.")
        );
        for (Tip t : kb) {
            for (String k : t.keys()) if (q.contains(k)) return t.answer();
        }
        return "Tell me which part you're stuck on — reproduction steps, expected vs actual result, "
             + "environment details, screenshots, or your quality score — and I'll give you a concrete tip. "
             + "You can also use the quick questions below.";
    }
}
