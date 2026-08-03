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

    @GetMapping("/{id}")
    public BugDto get(@PathVariable String id) { return bugService.get(id); }

    // ---- live helper for the report form ----
    @PostMapping("/preview/quality")
    public QualityDto previewQuality(@RequestBody CreateBugRequest req) {
        return bugService.previewQuality(req);
    }

    @GetMapping("/{id}/quality")
    public QualityDto quality(@PathVariable String id) { return bugService.quality(id); }

    /** Explainable priority (reasons the level was chosen). */
    @GetMapping("/{id}/priority")
    public PriorityDto priority(@PathVariable String id) { return bugService.priority(id); }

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

    // ---- file evidence: screenshot / attachment upload & download (essential req #5) ----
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
