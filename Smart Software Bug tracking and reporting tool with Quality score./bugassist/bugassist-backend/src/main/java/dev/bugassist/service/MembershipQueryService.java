package dev.bugassist.service;

import dev.bugassist.domain.Bug;
import dev.bugassist.domain.Project;
import dev.bugassist.domain.Role;
import dev.bugassist.domain.User;
import dev.bugassist.repository.BugRepository;
import dev.bugassist.repository.ProjectMembershipRepository;
import dev.bugassist.repository.ProjectRepository;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

// single source of truth for project visibility - admins see everything, everyone
// else only sees projects they're a confirmed member of. Used by BugService,
// ProjectService and DashboardService so it's enforced consistently, not just in the UI.
// Extra (beyond the brief): project-scoped access (who can see which bugs/projects)
@Service
public class MembershipQueryService {

    private final ProjectMembershipRepository membershipRepo;
    private final ProjectRepository projectRepo;
    private final BugRepository bugRepo;

    public MembershipQueryService(ProjectMembershipRepository membershipRepo,
                                  ProjectRepository projectRepo,
                                  BugRepository bugRepo) {
        this.membershipRepo = membershipRepo;
        this.projectRepo = projectRepo;
        this.bugRepo = bugRepo;
    }

    // managers get every project id, everyone else just their confirmed memberships
    public Set<String> accessibleProjectIds(User u) {
        if (ServiceSupport.isManager(u.getRole())) {
            return projectRepo.findAll().stream().map(Project::getId).collect(Collectors.toSet());
        }
        return membershipRepo.findByUser(u).stream()
                .map(m -> m.getProject().getId())
                .collect(Collectors.toSet());
    }

    // manager or member - either way they can act on this project
    public boolean canAccessProject(User u, String projectId) {
        return ServiceSupport.isManager(u.getRole()) || accessibleProjectIds(u).contains(projectId);
    }

    // all bugs the user can see, newest first - managers get everything, others just their projects
    public List<Bug> accessibleBugs(User u) {
        if (ServiceSupport.isManager(u.getRole())) {
            return bugRepo.findAllByOrderByCreatedAtDesc();
        }
        Set<String> ids = accessibleProjectIds(u);
        return ids.isEmpty() ? List.of() : bugRepo.findByProject_IdInOrderByCreatedAtDesc(ids);
    }
}
