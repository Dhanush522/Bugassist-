package dev.bugassist.dto;

import dev.bugassist.domain.Project;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;

// request/response shapes for projects
public class ProjectDtos {

    // Essential 3: body admin sends when creating a project (key is validated - max 6 chars)
    public record CreateProjectRequest(
            @NotBlank @Size(max = 6) String projectKey,
            @NotBlank String name,
            String description) { }

    // Essential 4: what I send back for each project, with its bug counts + members
    public record ProjectDto(String id, String projectKey, String name,
                             String description, long bugCount, long openCount,
                             List<UserDto> members) {
        public static ProjectDto from(Project p, long bugCount, long openCount, List<UserDto> members) {
            return new ProjectDto(p.getId(), p.getProjectKey(), p.getName(),
                    p.getDescription(), bugCount, openCount, members == null ? List.of() : members);
        }
        public static ProjectDto from(Project p, long bugCount, long openCount) {
            return from(p, bugCount, openCount, List.of());
        }
    }
}
