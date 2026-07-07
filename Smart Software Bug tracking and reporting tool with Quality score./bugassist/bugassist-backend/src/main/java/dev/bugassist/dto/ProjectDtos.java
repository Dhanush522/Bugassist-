package dev.bugassist.dto;

import dev.bugassist.domain.Project;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public class ProjectDtos {

    public record CreateProjectRequest(
            @NotBlank @Size(max = 6) String projectKey,
            @NotBlank String name,
            String description) { }

    public record ProjectDto(String id, String projectKey, String name,
                             String description, long bugCount, long openCount) {
        public static ProjectDto from(Project p, long bugCount, long openCount) {
            return new ProjectDto(p.getId(), p.getProjectKey(), p.getName(),
                    p.getDescription(), bugCount, openCount);
        }
    }
}
