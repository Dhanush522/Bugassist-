package dev.bugassist.controller;

import dev.bugassist.dto.BugDtos.*;
import dev.bugassist.service.BugService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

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

    // ---- live helpers for the report form ----
    @PostMapping("/preview/quality")
    public QualityDto previewQuality(@RequestBody CreateBugRequest req) {
        return bugService.previewQuality(req);
    }

    @PostMapping("/preview/duplicates")
    public List<DuplicateMatchDto> previewDuplicates(@RequestBody CreateBugRequest req) {
        return bugService.checkDuplicates(req);
    }

    // ---- triage panel (priority reasons, dev suggestions, duplicates) ----
    @GetMapping("/{id}/triage")
    public TriageDto triage(@PathVariable String id) { return bugService.triage(id); }

    @GetMapping("/{id}/quality")
    public QualityDto quality(@PathVariable String id) { return bugService.quality(id); }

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
}
