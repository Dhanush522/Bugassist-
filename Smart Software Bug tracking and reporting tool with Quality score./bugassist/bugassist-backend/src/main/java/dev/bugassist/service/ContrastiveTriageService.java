package dev.bugassist.service;

import dev.bugassist.domain.Bug;
import org.springframework.stereotype.Service;

import java.util.*;

/**
 * Contrastive Duplicate Triage (headline feature).
 *
 * <p>Where a plain detector only says "82% similar", this engine explains
 * <em>both sides</em> of the comparison and recommends an action. It is grounded
 * on the same TF&ndash;IDF representation used for detection, plus direct
 * structured-field comparison, so every line of the explanation is traceable to
 * the two reports — no black box, no hallucination.</p>
 *
 * <p>Research basis: duplicate reports carry useful <em>extra</em> information
 * (Bettenburg et&nbsp;al., 2008), which is why the design contrasts and links
 * rather than blindly merging and hiding.</p>
 */
@Service
public class ContrastiveTriageService {

    public enum Recommendation { DUPLICATE, RELATED, SEPARATE, NEEDS_INFO }

    /** One structured-field comparison line. */
    public record FieldDiff(String label, String valueThis, String valueOther, boolean same) { }

    public record Result(
            int similarity,                 // 0-100 blended similarity
            List<String> whySame,           // shared signals
            List<String> whyDifferent,      // distinguishing signals
            List<FieldDiff> fields,         // structured field comparison
            Recommendation recommendation,
            String recommendationReason,
            int confidence) { }             // 0-100 confidence in the recommendation

    private final NlpSupport nlp;
    private final DuplicateDetectionService duplicateService;
    private final QualityScoreService qualityService;

    public ContrastiveTriageService(NlpSupport nlp,
                                    DuplicateDetectionService duplicateService,
                                    QualityScoreService qualityService) {
        this.nlp = nlp;
        this.duplicateService = duplicateService;
        this.qualityService = qualityService;
    }

    private String textOf(Bug b) {
        return (b.getTitle() == null ? "" : b.getTitle()) + " "
             + (b.getDescription() == null ? "" : b.getDescription()) + " "
             + (b.getSteps() == null ? "" : b.getSteps()) + " "
             + (b.getActual() == null ? "" : b.getActual());
    }

    /** Contrast {@code thisBug} (the one being triaged) against {@code other} (an existing report). */
    public Result contrast(Bug thisBug, Bug other) {
        List<String> tThis = nlp.tokenize(textOf(thisBug));
        List<String> tOther = nlp.tokenize(textOf(other));
        Map<String, Double> idf = nlp.buildIdf(List.of(tThis, tOther));
        Map<String, Double> vThis = nlp.tfidf(tThis, idf);
        Map<String, Double> vOther = nlp.tfidf(tOther, idf);

        double blended = duplicateService.similarity(thisBug, other);
        int similarity = (int) Math.round(blended * 100);

        // ---- why the two reports may be the SAME ----
        List<String> whySame = new ArrayList<>();
        List<String> shared = nlp.sharedTerms(vThis, vOther, 6);
        if (!shared.isEmpty()) whySame.add("Both reports describe: " + join(shared));
        if (sameStr(thisBug.getCategory(), other.getCategory()) && thisBug.getCategory() != null)
            whySame.add("Same functional area: " + thisBug.getCategory());
        if (thisBug.getProject() != null && other.getProject() != null
                && Objects.equals(thisBug.getProject().getId(), other.getProject().getId()))
            whySame.add("Reported against the same project");
        if (sameEnum(thisBug.getSeverity(), other.getSeverity()) && thisBug.getSeverity() != null)
            whySame.add("Both rated " + pretty(thisBug.getSeverity().name()) + " severity");
        if (whySame.isEmpty()) whySame.add("Only weak textual overlap between the two reports");

        // ---- why they may be DIFFERENT ----
        List<String> whyDiff = new ArrayList<>();
        List<String> onlyThis = nlp.distinctiveTerms(vThis, vOther, 5);
        List<String> onlyOther = nlp.distinctiveTerms(vOther, vThis, 5);
        if (!onlyThis.isEmpty()) whyDiff.add("Only this report mentions: " + join(onlyThis));
        if (!onlyOther.isEmpty()) whyDiff.add("Only the other report mentions: " + join(onlyOther));
        if (!sameStr(thisBug.getCategory(), other.getCategory()))
            whyDiff.add("Different categories (" + nz(thisBug.getCategory()) + " vs " + nz(other.getCategory()) + ")");
        if (thisBug.getBrowser() != null && other.getBrowser() != null
                && !sameStr(thisBug.getBrowser(), other.getBrowser()))
            whyDiff.add("Different browser (" + thisBug.getBrowser() + " vs " + other.getBrowser() + ")");
        if (thisBug.getDevice() != null && other.getDevice() != null
                && !sameStr(thisBug.getDevice(), other.getDevice()))
            whyDiff.add("Different device (" + thisBug.getDevice() + " vs " + other.getDevice() + ")");
        if (whyDiff.isEmpty()) whyDiff.add("No clear distinguishing details found");

        // ---- structured field comparison table ----
        List<FieldDiff> fields = new ArrayList<>();
        fields.add(diff("Category", thisBug.getCategory(), other.getCategory()));
        fields.add(diff("Severity", enumStr(thisBug.getSeverity()), enumStr(other.getSeverity())));
        fields.add(diff("Frequency", enumStr(thisBug.getFrequency()), enumStr(other.getFrequency())));
        fields.add(diff("Browser", thisBug.getBrowser(), other.getBrowser()));
        fields.add(diff("Device", thisBug.getDevice(), other.getDevice()));

        // ---- recommendation ----
        boolean sameCategory = sameStr(thisBug.getCategory(), other.getCategory()) && thisBug.getCategory() != null;
        int distinctDetails = onlyThis.size() + onlyOther.size();
        int qThis = qualityService.score(thisBug);
        int qOther = qualityService.score(other);

        Recommendation rec;
        String reason;
        int confidence;
        if (blended >= 0.60 && sameCategory && distinctDetails <= 2) {
            rec = Recommendation.DUPLICATE;
            confidence = clamp((int) Math.round(blended * 100));
            reason = "Very high textual overlap in the same area with almost no distinguishing details.";
        } else if (blended >= 0.30 || (blended >= 0.22 && sameCategory)) {
            rec = Recommendation.RELATED;
            confidence = clamp(55 + (int) Math.round((blended - 0.30) * 120));
            reason = "Meaningful shared context, but each report carries distinct details — likely related, not the same bug.";
        } else if (Math.min(qThis, qOther) < 45) {
            rec = Recommendation.NEEDS_INFO;
            confidence = 50;
            reason = "Overlap is weak and one report is thin on detail — gather more information before deciding.";
        } else {
            rec = Recommendation.SEPARATE;
            confidence = clamp(60 + (int) Math.round((0.30 - blended) * 80));
            reason = "Low overlap and distinct details on both sides — treat as separate bugs.";
        }

        return new Result(similarity, whySame, whyDiff, fields, rec, reason, confidence);
    }

    private FieldDiff diff(String label, String a, String b) {
        return new FieldDiff(label, nz(a), nz(b), sameStr(a, b));
    }

    private static boolean sameStr(String a, String b) {
        return Objects.equals(a == null ? null : a.trim(), b == null ? null : b.trim());
    }
    private static boolean sameEnum(Enum<?> a, Enum<?> b) { return a != null && a == b; }
    private static String enumStr(Enum<?> e) { return e == null ? null : pretty(e.name()); }
    private static String nz(String s) { return (s == null || s.isBlank()) ? "—" : s; }
    private static String join(List<String> xs) { return String.join(", ", xs); }
    private static int clamp(int x) { return Math.max(0, Math.min(99, x)); }

    private static String pretty(String enumName) {
        String n = enumName.toLowerCase().replace('_', ' ');
        return Character.toUpperCase(n.charAt(0)) + n.substring(1);
    }
}
