package dev.bugassist.service;

import dev.bugassist.domain.Bug;
import dev.bugassist.domain.BugStatus;
import dev.bugassist.domain.Project;
import dev.bugassist.domain.User;
import dev.bugassist.dto.ProjectDtos.*;
import dev.bugassist.dto.UserDto;
import dev.bugassist.exception.ApiException;
import dev.bugassist.repository.BugRepository;
import dev.bugassist.repository.ProjectMembershipRepository;
import dev.bugassist.repository.ProjectRepository;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Set;

import static dev.bugassist.service.ServiceSupport.currentUser;

// Essential 3: admin can create software projects
// Essential 4: manage projects - every bug is tied to one of these
// handles listing/creating projects and looking one up by id
@Service
public class ProjectService {

    private final ProjectRepository projectRepo;
    private final BugRepository bugRepo;
    private final ProjectMembershipRepository membershipRepo;
    private final MembershipQueryService membershipQuery;

    public ProjectService(ProjectRepository projectRepo, BugRepository bugRepo,
                          ProjectMembershipRepository membershipRepo,
                          MembershipQueryService membershipQuery) {
        this.projectRepo = projectRepo;
        this.bugRepo = bugRepo;
        this.membershipRepo = membershipRepo;
        this.membershipQuery = membershipQuery;
    }

    public List<ProjectDto> list() {
        // admin sees every project, everyone else just the ones they belong to
        User me = currentUser();
        Set<String> accessible = membershipQuery.accessibleProjectIds(me);
        List<Bug> allBugs = bugRepo.findAll();
        return projectRepo.findAll().stream()
                .filter(p -> accessible.contains(p.getId()))
                .map(p -> {
                    long total = allBugs.stream()
                            .filter(b -> b.getProject().getId().equals(p.getId())).count();
                    long open = allBugs.stream()
                            .filter(b -> b.getProject().getId().equals(p.getId()))
                            .filter(b -> b.getStatus() != BugStatus.RESOLVED
                                      && b.getStatus() != BugStatus.CLOSED
                                      && b.getStatus() != BugStatus.DUPLICATE).count();
                    List<UserDto> members = membershipRepo.findByProject(p).stream()
                            .map(m -> UserDto.from(m.getUser())).toList();
                    return ProjectDto.from(p, total, open, members);
                }).toList();
    }

    // Essential 3: create a new project (admin only, checked in SecurityConfig).
    // key has to be unique so I uppercase + check before saving.
    public ProjectDto create(CreateProjectRequest req) {
        String key = req.projectKey().trim().toUpperCase();
        if (projectRepo.existsByProjectKeyIgnoreCase(key)) {
            throw ApiException.conflict("A project with key '" + key + "' already exists.");
        }
        Project p = new Project(key, req.name().trim(),
                req.description() == null ? "" : req.description().trim());
        projectRepo.save(p);
        return ProjectDto.from(p, 0, 0);
    }

    // Essential 4: grab a project by id or 404 - other services use this a lot
    public Project require(String id) {
        return projectRepo.findById(id)
                .orElseThrow(() -> ApiException.notFound("Project not found: " + id));
    }
}
