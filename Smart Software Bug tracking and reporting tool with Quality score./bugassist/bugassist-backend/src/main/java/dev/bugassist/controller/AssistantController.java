package dev.bugassist.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.bugassist.service.AiTextService;
import org.springframework.web.bind.annotation.*;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Bug Report Helper chatbot endpoint (desirable req #1, upgraded to free-text).
 * Answers questions about writing better reports — via free local Ollama when
 * enabled, otherwise a grounded rule-based knowledge base. It never edits the
 * user's report.
 */
@RestController
@RequestMapping("/api/assistant")
public class AssistantController {

    private final AiTextService aiTextService;
    private final ObjectMapper mapper = new ObjectMapper();

    public AssistantController(AiTextService aiTextService) {
        this.aiTextService = aiTextService;
    }

    public record HelpRequest(String question) { }
    public record HelpResponse(String answer, boolean aiGenerated) { }

    @PostMapping("/help")
    public HelpResponse help(@RequestBody HelpRequest req) {
        String question = req.question() == null ? "" : req.question();
        String fallback = knowledgeBaseAnswer(question);
        return new HelpResponse(aiTextService.assist(question, fallback), aiTextService.isEnabled());
    }

    // ---- AI guided report interview (for general users) ----
    public record Turn(String role, String content) { }
    public record InterviewRequest(List<Turn> messages) { }

    /**
     * Conversational report builder for general (non-technical) users. The LLM
     * asks one short question at a time, understands brief/one-word answers, and
     * when it has enough returns a structured draft the user confirms before
     * submitting. Requires the AI layer to be enabled (Ollama or Grok).
     * Response: { aiAvailable, ready, question, draft{...} }.
     */
    @PostMapping("/report-interview")
    public Map<String, Object> reportInterview(@RequestBody InterviewRequest req) {
        Map<String, Object> out = new LinkedHashMap<>();
        if (!aiTextService.isEnabled()) {
            out.put("aiAvailable", false);
            out.put("ready", false);
            out.put("question", "The guided AI report needs the AI model enabled. Install Ollama "
                    + "(ollama pull llama3.2), set spring.ai.model.chat=ollama and bugassist.ai.enabled=true, "
                    + "then restart — or fill the form manually below.");
            return out;
        }
        out.put("aiAvailable", true);

        StringBuilder convo = new StringBuilder();
        for (Turn t : (req.messages() == null ? List.<Turn>of() : req.messages())) {
            convo.append(t.role()).append(": ").append(t.content()).append('\n');
        }
        String prompt = """
            You are a friendly bug-report assistant interviewing a NON-TECHNICAL user. Ask ONE short,
            simple question at a time. Accept brief or one-word answers and infer sensibly. Do NOT repeat
            a topic the user already answered. Ask enough questions (around 6-9) to build a COMPLETE
            report, covering ALL of these before you finish:
              1. what went wrong (the main problem)
              2. which page / screen / feature it happened on
              3. the steps that lead to it (how to make it happen)
              4. what they expected to happen
              5. what actually happened, and any exact error message shown
              6. how often it happens (every time / sometimes / rarely)
              7. what device and web browser they were using
              8. whether they have a screenshot or the error text they can attach
            Only once these are covered, STOP asking and produce a clear report draft in the user's words.

            Reply with ONLY a JSON object, no prose, in ONE of these two shapes:
              {"ready": false, "question": "<the next single question>"}
              {"ready": true, "draft": {
                 "title": "...", "description": "...", "steps": "...",
                 "expected": "...", "actual": "...",
                 "category": "<one of: UI/Frontend, API/Backend, Database, Authentication, Performance, Security, Payments, Mobile, Other>",
                 "browser": "<Chrome|Firefox|Safari|Edge|Other / N/A, or empty if unknown>",
                 "device": "<Desktop|Laptop|Tablet|Mobile|Server, or empty if unknown>",
                 "severity": "<BLOCKER|MAJOR|MINOR|TRIVIAL, or empty>",
                 "frequency": "<ALWAYS|OFTEN|SOMETIMES|RARELY, or empty>",
                 "hasScreenshot": <true or false>}}

            Conversation so far:
            %s
            """.formatted(convo.toString().isBlank() ? "(the user has not said anything yet)" : convo);

        String raw = aiTextService.rawOrNull(prompt);
        if (raw == null) {
            out.put("ready", false);
            out.put("question", "Sorry, the assistant is unavailable right now — please fill the form manually.");
            return out;
        }
        JsonNode json = extractJson(raw);
        if (json == null) {                          // model didn't return JSON -> treat text as a question
            out.put("ready", false);
            out.put("question", raw);
            return out;
        }
        boolean ready = json.path("ready").asBoolean(false);
        out.put("ready", ready);
        if (ready && json.has("draft")) {
            JsonNode d = json.get("draft");
            Map<String, String> draft = new LinkedHashMap<>();
            for (String k : List.of("title", "description", "steps", "expected", "actual",
                    "category", "browser", "device", "severity", "frequency")) {
                draft.put(k, d.path(k).asText(""));
            }
            draft.put("hasScreenshot", String.valueOf(d.path("hasScreenshot").asBoolean(false)));
            out.put("draft", draft);
        } else {
            out.put("question", json.path("question").asText("Could you tell me a bit more?"));
        }
        return out;
    }

    /** Pull the first {...} object out of an LLM reply (tolerant of surrounding prose). */
    private JsonNode extractJson(String raw) {
        int start = raw.indexOf('{'), end = raw.lastIndexOf('}');
        if (start < 0 || end <= start) return null;
        try {
            return mapper.readTree(raw.substring(start, end + 1));
        } catch (Exception e) {
            return null;
        }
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
