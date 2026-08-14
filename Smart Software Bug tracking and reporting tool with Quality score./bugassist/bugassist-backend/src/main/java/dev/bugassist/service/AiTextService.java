package dev.bugassist.service;

import org.springframework.ai.chat.model.ChatModel;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Optional, guarded Spring AI layer.
 *
 * <p><strong>Hybrid, rule-first design.</strong> Every triage <em>decision</em>
 * (priority, duplicates, which interview topics to ask) is made by the
 * deterministic rule/NLP engines. Spring AI is used only to <em>re-phrase</em>
 * already-chosen text more naturally. This means:</p>
 * <ul>
 *   <li>The AI can never invent a decision or a hallucinated question — the
 *       topics are fixed by {@link InterviewService}.</li>
 *   <li>It is <strong>free</strong>: it targets a local <a
 *       href="https://ollama.com">Ollama</a> model (e.g. llama3.2), so there is
 *       no API key and no cost.</li>
 *   <li>It is <strong>fully optional</strong>: disabled by default
 *       ({@code bugassist.ai.enabled=false}) and, even when enabled, any error
 *       or a missing/stopped Ollama simply falls back to the grounded template.
 *       The application always runs.</li>
 * </ul>
 */
@Service
public class AiTextService {

    private final ObjectProvider<ChatModel> chatModelProvider;
    private final boolean enabled;

    public AiTextService(ObjectProvider<ChatModel> chatModelProvider,
                         @Value("${bugassist.ai.enabled:false}") boolean enabled) {
        this.chatModelProvider = chatModelProvider;
        this.enabled = enabled;
    }

    public boolean isEnabled() {
        return enabled && chatModelProvider.getIfAvailable() != null;
    }

    /** Low-level completion with a guaranteed fallback. Never throws. */
    private String complete(String prompt, String fallback) {
        if (!enabled) return fallback;
        try {
            ChatModel model = chatModelProvider.getIfAvailable();
            if (model == null) return fallback;
            String out = model.call(prompt);
            return (out == null || out.isBlank()) ? fallback : out.trim();
        } catch (Exception e) {
            return fallback;   // Ollama not running / any error -> grounded fallback
        }
    }

    /** Raw completion, or null when AI is off/unavailable (the caller decides the fallback). */
    public String rawOrNull(String prompt) {
        if (!isEnabled()) return null;
        try {
            ChatModel model = chatModelProvider.getIfAvailable();
            if (model == null) return null;
            String out = model.call(prompt);
            return (out == null || out.isBlank()) ? null : out.trim();
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * Re-phrase a list of curated interview questions in a warmer, plain-English
     * voice, preserving one question per line and the original meaning. Returns
     * the originals unchanged if AI is off/unavailable or the output doesn't line
     * up — so the reporter always sees exactly {@code questions.size()} items.
     */
    public List<String> naturaliseQuestions(String category, List<String> questions) {
        if (!isEnabled() || questions.isEmpty()) return questions;
        String numbered = String.join("\n",
                java.util.stream.IntStream.range(0, questions.size())
                        .mapToObj(i -> (i + 1) + ". " + questions.get(i)).toList());
        String prompt = """
            You are a friendly QA assistant helping a user finish a %s bug report.
            Rewrite each of the following follow-up questions to be clear, warm and concise.
            Keep the SAME meaning and the SAME number of questions, one per line, no numbering, no extra text.

            %s
            """.formatted(category, numbered);
        String raw = complete(prompt, null);
        if (raw == null) return questions;
        List<String> lines = raw.lines()
                .map(l -> l.replaceFirst("^\\s*\\d+[.)]\\s*", "").trim())
                .filter(l -> !l.isEmpty())
                .toList();
        return lines.size() == questions.size() ? lines : questions;   // strict 1:1 or fall back
    }

    /**
     * Summarise a bug report + its discussion in a few factual sentences, grounded
     * ONLY in the supplied content. Returns {@code fallback} (a rule-based
     * extractive summary) when AI is off/unavailable — so summarisation works with
     * or without Ollama.
     */
    public String summarise(String content, String fallback) {
        if (!isEnabled() || content == null || content.isBlank()) return fallback;
        String prompt = """
            You are a senior software developer. Summarise the following bug report and its
            discussion in 2-3 clear, factual sentences for a developer picking it up.
            Use ONLY the information provided — do not invent details, causes or fixes.

            %s
            """.formatted(content);
        return complete(prompt, fallback);
    }

    /**
     * Bug Report Helper assistant. Answers a free-text question about how to write
     * a clearer, more reproducible bug report. It <strong>guides</strong> only —
     * it must not write the report for the user or invent product details. Falls
     * back to the rule-based knowledge base when AI is off/unavailable.
     */
    public String assist(String question, String fallback) {
        if (!isEnabled() || question == null || question.isBlank()) return fallback;
        String prompt = """
            You are the "Bug Report Helper" inside a bug-tracking tool. A user is filling in a
            bug report and asks the question below. Give a short, practical answer (2-4 sentences)
            that helps them write a clearer, more reproducible report. Do NOT write the report for
            them, and do not invent any product-specific details you were not given.

            Question: %s
            """.formatted(question.trim());
        return complete(prompt, fallback);
    }
}
