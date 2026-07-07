package dev.bugassist.controller;

import dev.bugassist.dto.ProjectDtos.*;
import dev.bugassist.service.ProjectService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/projects")
public class ProjectController {

    private final ProjectService projectService;
    public ProjectController(ProjectService projectService) { this.projectService = projectService; }

    @GetMapping
    public List<ProjectDto> list() { return projectService.list(); }

    // admin-only enforced in SecurityConfig
    @PostMapping
    public ProjectDto create(@Valid @RequestBody CreateProjectRequest req) {
        return projectService.create(req);
    }
}
