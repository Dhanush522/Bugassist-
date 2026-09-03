package dev.bugassist.repository;

import dev.bugassist.domain.Project;
import org.springframework.data.jpa.repository.JpaRepository;

// projects store - the existsBy check stops me creating two projects with the same key.
public interface ProjectRepository extends JpaRepository<Project, String> {
    boolean existsByProjectKeyIgnoreCase(String projectKey);
}
