package dev.bugassist.dto;

import dev.bugassist.domain.User;

import java.util.Set;

// Essential 2: the safe user shape I send to the front-end - note there's NO password field,
// so the hash never leaves the server. carries the role so the UI can show/hide things.
public record UserDto(String id, String name, String email, String role,
                      Set<String> skills, String color,
                      String bio, String experience, String specialty, boolean blocked) {
    public static UserDto from(User u) {
        return new UserDto(u.getId(), u.getName(), u.getEmail(),
                u.getRole().name(), u.getSkills(), u.getColor(),
                u.getBio(), u.getExperience(), u.getSpecialty(), u.isBlocked());
    }
}
