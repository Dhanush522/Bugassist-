package dev.bugassist.service;

import org.springframework.ai.chat.model.ChatModel;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.List;

// Optional Spring AI wrapper - rules/NLP still make every actual decision (priority,
// duplicates, interview topics), this just rewords already-chosen text more naturally.
// Talks to a local Ollama model so it's free, off by default, and always has a fallback
// if Ollama isn't running.
// Desirable 1: the model behind the bug-report help chat box (assist() below)
// Extra (beyond the brief): also naturalises interview questions + summarises reports
@Service
public class AiTextService {

    // hard cap on how much user text we ever forward to the model, so one caller can't
    // run up cost/latency by pasting a huge blob - anything longer is truncated
    private static final int MAX_INPUT_CHARS = 4000;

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

    // calls the model, always returns something - never throws
    private String complete(String prompt, String fallback) {
        if (!enabled) return fallback;
        try {
            ChatModel model = chatModelProvider.getIfAvailable();
            if (model == null) return fallback;
            String out = model.call(prompt);
            return (out == null || out.isBlank()) ? fallback : out.trim();
        } catch (Exception e) {
            return fallback;   // Ollama down or errored, just use the fallback text
        }
    }

    // returns null instead of a fallback when AI's off - lets the caller pick what to show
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

    // rewords the interview questions to sound friendlier, one per line - if AI is off
    // or the count doesn't match up after rewording, just returns the originals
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
        return lines.size() == questions.size() ? lines : questions;   // counts must match or bail
    }

    // summarises the report + discussion in a couple sentences, sticking strictly to
    // what's given; falls back to the rule-based summary if AI is off
    public String summarise(String content, String fallback) {
        if (!isEnabled() || content == null || content.isBlank()) return fallback;
        String prompt = """
            You are a senior software developer. Summarise the following bug report and its
            discussion in 2-3 clear, factual sentences for a developer picking it up.
            Use ONLY the information provided — do not invent details, causes or fixes.

            %s
            """.formatted(cap(content));
        return complete(prompt, fallback);
    }

    // keep forwarded user text within a sane bound
    private static String cap(String s) {
        if (s == null) return "";
        return s.length() <= MAX_INPUT_CHARS ? s : s.substring(0, MAX_INPUT_CHARS);
    }

    // Desirable 1: answers free-text questions about writing a better bug report - just guides,
    // never writes the report itself. Falls back to the canned KB when AI's off.
    public String assist(String question, String fallback) {
        if (!isEnabled() || question == null || question.isBlank()) return fallback;
        String prompt = """
            You are the "Bug Report Helper" inside a bug-tracking tool. A user is filling in a
            bug report and asks the question below. Give a short, practical answer (2-4 sentences)
            that helps them write a clearer, more reproducible report. Do NOT write the report for
            them, and do not invent any product-specific details you were not given.

            Question: %s
            """.formatted(cap(question.trim()));
        return complete(prompt, fallback);
    }
}
