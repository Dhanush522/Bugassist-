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
}
