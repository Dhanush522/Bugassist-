package dev.bugassist.controller;

import dev.bugassist.dto.BugDtos.*;
import dev.bugassist.service.BugService;
import jakarta.validation.Valid;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@RestController
@RequestMapping("/api/bugs")
public class BugController {

    private final BugService bugService;
    public BugController(BugService bugService) { this.bugService = bugService; }

    // ---- create & read ----
    @PostMapping
    public BugDto create(@Valid @RequestBody CreateBugRequest req) {
        return bugService.create(req);
    }

    @GetMapping
    public List<BugDto> list() { return bugService.list(); }

    /** Export the caller's visible bugs as CSV (optional req). */
    @GetMapping(value = "/export.csv", produces = "text/csv")
    public ResponseEntity<String> exportCsv() {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"bugs.csv\"")
                .body(bugService.exportCsv());
    }

    /** Admin: backfill pgvector embeddings for all bugs (no-op unless pgvector + embeddings enabled). */
    @PostMapping("/pgvector/reindex")
    public java.util.Map<String, Integer> reindexEmbeddings() {
        return java.util.Map.of("indexed", bugService.reindexEmbeddings());
    }

    @GetMapping("/{id}")
    public BugDto get(@PathVariable String id) { return bugService.get(id); }

    // ---- live helpers for the report form ----
    @PostMapping("/preview/quality")
    public QualityDto previewQuality(@RequestBody CreateBugRequest req) {
        return bugService.previewQuality(req);
    }

    @PostMapping("/preview/duplicates")
    public List<DuplicateMatchDto> previewDuplicates(@RequestBody CreateBugRequest req) {
        return bugService.checkDuplicates(req);
    }

    // ---- triage panel (priority reasons, de-inflation, dev suggestions, contrastive duplicates) ----
    @GetMapping("/{id}/triage")
    public TriageDto triage(@PathVariable String id) { return bugService.triage(id); }

    @GetMapping("/{id}/quality")
    public QualityDto quality(@PathVariable String id) { return bugService.quality(id); }

    /** Grounded summary of the report + discussion (LLM if enabled, else rule-based). */
    @GetMapping("/{id}/summary")
    public SummaryDto summary(@PathVariable String id) { return bugService.summarise(id); }

    /** Contrastive analysis of this bug against another report. */
    @GetMapping("/{id}/contrast/{otherId}")
    public ContrastiveDto contrast(@PathVariable String id, @PathVariable String otherId) {
        return bugService.contrast(id, otherId);
    }

    // ---- adaptive reproducibility interview ----
    @GetMapping("/{id}/interview")
    public InterviewDto interview(@PathVariable String id) { return bugService.interview(id); }

    @PostMapping("/{id}/interview")
    public InterviewResultDto submitInterview(@PathVariable String id,
                                              @RequestBody InterviewAnswersRequest req) {
        return bugService.submitInterview(id, req.answers());
    }

    // ---- actions ----
    @PutMapping("/{id}/status")
    public BugDto updateStatus(@PathVariable String id, @Valid @RequestBody UpdateStatusRequest req) {
        return bugService.updateStatus(id, req.status());
    }

    @PutMapping("/{id}/assign")
    public BugDto assign(@PathVariable String id, @RequestBody AssignRequest req) {
        return bugService.assign(id, req.developerId());
    }

    @PostMapping("/{id}/comments")
    public BugDto comment(@PathVariable String id, @Valid @RequestBody CommentRequest req) {
        return bugService.addComment(id, req.text());
    }

    @PutMapping("/{id}/duplicate")
    public BugDto markDuplicate(@PathVariable String id, @Valid @RequestBody MarkDuplicateRequest req) {
        return bugService.markDuplicate(id, req.originalBugId());
    }

    /** Link two reports as related (not the same bug) — contrastive triage action. */
    @PutMapping("/{id}/related")
    public BugDto markRelated(@PathVariable String id, @Valid @RequestBody MarkRelatedRequest req) {
        return bugService.markRelated(id, req.otherBugId());
    }

    /** Post a request-for-information comment to the reporter — contrastive triage action. */
    @PostMapping("/{id}/request-info")
    public BugDto requestInfo(@PathVariable String id, @RequestBody RequestInfoRequest req) {
        return bugService.requestInfo(id, req.message());
    }

    /** Attach / clear an external tracker (GitHub / GitLab) issue link. */
    @PutMapping("/{id}/external-link")
    public BugDto setExternalLink(@PathVariable String id, @RequestBody ExternalLinkRequest req) {
        return bugService.setExternalLink(id, req.url());
    }

    // ---- file evidence upload / download (essential req #5) ----
    @PostMapping("/{id}/attachments")
    public BugDto uploadAttachment(@PathVariable String id, @RequestParam("file") MultipartFile file) {
        return bugService.addAttachment(id, file);
    }

    @GetMapping("/{id}/attachments/{attachmentId}")
    public ResponseEntity<Resource> downloadAttachment(@PathVariable String id,
                                                       @PathVariable String attachmentId) {
        var content = bugService.readAttachment(id, attachmentId);
        MediaType type;
        try { type = MediaType.parseMediaType(content.contentType()); }
        catch (Exception e) { type = MediaType.APPLICATION_OCTET_STREAM; }
        return ResponseEntity.ok()
                .contentType(type)
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"" + content.filename() + "\"")
                .body(new ByteArrayResource(content.data()));
    }
}
