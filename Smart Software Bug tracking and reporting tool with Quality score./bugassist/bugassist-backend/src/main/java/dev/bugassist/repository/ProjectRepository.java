package dev.bugassist.repository;

import dev.bugassist.domain.Project;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProjectRepository extends JpaRepository<Project, String> {
    boolean existsByProjectKeyIgnoreCase(String projectKey);
}
