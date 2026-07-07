package dev.bugassist.service;

import dev.bugassist.domain.User;
import dev.bugassist.exception.ApiException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/** Small helpers shared by services. */
@Component
public final class ServiceSupport {

    /** Leniently parse an enum from a client string (case-insensitive). Null/blank -> null. */
    public static <E extends Enum<E>> E parseEnum(Class<E> type, String value) {
        if (value == null || value.isBlank()) return null;
        try {
            return Enum.valueOf(type, value.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            throw ApiException.badRequest("Invalid value '" + value + "' for " + type.getSimpleName());
        }
    }

    /** The authenticated user, injected by JwtAuthFilter. */
    public static User currentUser() {
        Object principal = SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        if (principal instanceof User u) return u;
        throw ApiException.forbidden("Not authenticated");
    }
}
