package com.bugtracker.features.auth.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.*;

@Getter @Setter @NoArgsConstructor @AllArgsConstructor
public class LoginRequest {
    private String username;
    private String usernameOrEmail;

    @NotBlank(message = "Password is required")
    private String password;

    public String getLoginIdentifier() {
        if (usernameOrEmail != null && !usernameOrEmail.isBlank()) {
            return usernameOrEmail;
        }
        return username;
    }
}
