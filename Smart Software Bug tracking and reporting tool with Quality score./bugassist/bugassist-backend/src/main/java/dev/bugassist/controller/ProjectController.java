package dev.bugassist.controller;

import dev.bugassist.dto.ProjectDtos.*;
import dev.bugassist.service.ProjectService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

import java.util.List;

// Essential 3 + 4: create and list software projects (bugs all tie back to these)
@RestController
@RequestMapping("/api/projects")
public class ProjectController {

    private final ProjectService projectService;
    public ProjectController(ProjectService projectService) { this.projectService = projectService; }

    // Essential 4: list projects the user can see (admin sees all)
    @GetMapping
    public List<ProjectDto> list() { return projectService.list(); }

    // Essential 3: create a project - admin, project manager, enforced in SecurityConfig
    @PostMapping
    public ProjectDto create(@Valid @RequestBody CreateProjectRequest req) {
        return projectService.create(req);
    }
}
