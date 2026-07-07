package dev.bugassist.dto;

import dev.bugassist.domain.Role;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public class AuthDtos {

    public record RegisterRequest(
            @NotBlank String name,
            @Email @NotBlank String email,
            @NotBlank @Size(min = 4, message = "Password must be at least 4 characters") String password,
            Role role) { }

    public record LoginRequest(
            @Email @NotBlank String email,
            @NotBlank String password) { }

    public record AuthResponse(String token, UserDto user) { }
}
