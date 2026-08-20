package dev.bugassist.dto;

import dev.bugassist.domain.User;

import java.util.Set;

public record UserDto(String id, String name, String email, String role,
                      Set<String> skills, String color,
                      String bio, String experience, String specialty, boolean blocked) {
    public static UserDto from(User u) {
        return new UserDto(u.getId(), u.getName(), u.getEmail(),
                u.getRole().name(), u.getSkills(), u.getColor(),
                u.getBio(), u.getExperience(), u.getSpecialty(), u.isBlocked());
    }
}
