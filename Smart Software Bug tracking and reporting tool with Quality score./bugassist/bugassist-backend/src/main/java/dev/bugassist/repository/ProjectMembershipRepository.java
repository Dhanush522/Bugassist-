package dev.bugassist.repository;

import dev.bugassist.domain.Project;
import dev.bugassist.domain.ProjectMembership;
import dev.bugassist.domain.User;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

// Essential 2 (project scoping): who's a member of what - drives the team view and role-scoping.
public interface ProjectMembershipRepository extends JpaRepository<ProjectMembership, String> {
    List<ProjectMembership> findByUser(User user);
    List<ProjectMembership> findByProject(Project project);
    Optional<ProjectMembership> findByUserAndProject(User user, Project project);
    boolean existsByUserAndProject(User user, Project project);
    void deleteByUserAndProject(User user, Project project);
}
