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

// all the /api/bugs endpoints - thin, they just hand off to BugService which does the work
// covers Essential 5-12 between them (see each method / BugService for the exact tag)
@RestController
@RequestMapping("/api/bugs")
public class BugController {

    private final BugService bugService;
    public BugController(BugService bugService) { this.bugService = bugService; }

    // ---- create & read ----
    // Essential 5/6/7: submit a new report
    @PostMapping
    public BugDto create(@Valid @RequestBody CreateBugRequest req) {
        return bugService.create(req);
    }

    // Essential 8: list bugs (search/filter is applied client-side over this)
    @GetMapping
    public List<BugDto> list() { return bugService.list(); }

    // Optional (stretch): dump whatever bugs this user can see to CSV
    @GetMapping(value = "/export.csv", produces = "text/csv")
    public ResponseEntity<String> exportCsv() {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"bugs.csv\"")
                .body(bugService.exportCsv());
    }

    // Optional (stretch): admin only - rebuilds pgvector embeddings for everything, no-op if off
    @PostMapping("/pgvector/reindex")
    public java.util.Map<String, Integer> reindexEmbeddings() {
        return java.util.Map.of("indexed", bugService.reindexEmbeddings());
    }

    @GetMapping("/{id}")
    public BugDto get(@PathVariable String id) { return bugService.get(id); }

    // ---- live helpers for the report form ----
    // Essential 7: live quality score as they type
    @PostMapping("/preview/quality")
    public QualityDto previewQuality(@RequestBody CreateBugRequest req) {
        return bugService.previewQuality(req);
    }

    // Essential 12: live "this might be a duplicate" check as they type
    @PostMapping("/preview/duplicates")
    public List<DuplicateMatchDto> previewDuplicates(@RequestBody CreateBugRequest req) {
        return bugService.checkDuplicates(req);
    }

    // ---- triage panel (priority reasons, de-inflation, dev suggestions, contrastive duplicates) ----
    @GetMapping("/{id}/triage")
    public TriageDto triage(@PathVariable String id) { return bugService.triage(id); }

    @GetMapping("/{id}/quality")
    public QualityDto quality(@PathVariable String id) { return bugService.quality(id); }

    // summarises the report + comments, uses the LLM if it's on else falls back to rules
    @GetMapping("/{id}/summary")
    public SummaryDto summary(@PathVariable String id) { return bugService.summarise(id); }

    /** Contrastive analysis of this bug against another report. */
    @GetMapping("/{id}/contrast/{otherId}")
    public ContrastiveDto contrast(@PathVariable String id, @PathVariable String otherId) {
        return bugService.contrast(id, otherId);
    }

    // ---- adaptive reproducibility interview (Extra, beyond the brief) ----
    @GetMapping("/{id}/interview")
    public InterviewDto interview(@PathVariable String id) { return bugService.interview(id); }

    @PostMapping("/{id}/interview")
    public InterviewResultDto submitInterview(@PathVariable String id,
                                              @RequestBody InterviewAnswersRequest req) {
        return bugService.submitInterview(id, req.answers());
    }

    // ---- actions ----
    // Essential 9: move the bug through its status workflow
    @PutMapping("/{id}/status")
    public BugDto updateStatus(@PathVariable String id, @Valid @RequestBody UpdateStatusRequest req) {
        return bugService.updateStatus(id, req.status());
    }

    // Essential 12: assign a developer (acting on the suggestion)
    @PutMapping("/{id}/assign")
    public BugDto assign(@PathVariable String id, @RequestBody AssignRequest req) {
        return bugService.assign(id, req.developerId());
    }

    // Essential 10: add a comment
    @PostMapping("/{id}/comments")
    public BugDto comment(@PathVariable String id, @Valid @RequestBody CommentRequest req) {
        return bugService.addComment(id, req.text());
    }

    // Essential 11: mark this report a duplicate of an original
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

    // Optional (stretch): attach / clear an external tracker (GitHub / GitLab) issue link
    @PutMapping("/{id}/external-link")
    public BugDto setExternalLink(@PathVariable String id, @RequestBody ExternalLinkRequest req) {
        return bugService.setExternalLink(id, req.url());
    }

    // ---- file evidence upload / download (Essential 5) ----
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
