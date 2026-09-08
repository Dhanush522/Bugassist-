package dev.bugassist.service;

import dev.bugassist.domain.Role;
import dev.bugassist.domain.User;
import dev.bugassist.exception.ApiException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

// grab-bag of small helpers shared across services (roles, enum parsing, current user)
// Extra (beyond the brief): the role/manager guards that back project-scoped access
@Component
public final class ServiceSupport {

    // "manager" = ADMIN or PROJECT_MANAGER - can manage projects/users/assignments and
    // see org-wide analytics. PROJECT_MANAGER is still limited by guardManagedTarget below.
    public static boolean isManager(Role role) {
        return role == Role.ADMIN || role == Role.PROJECT_MANAGER ;
    }

    // stops a PROJECT_MANAGER from touching an ADMIN or another PROJECT_MANAGER account -
    // ADMINs can act on anyone. Call this before any manager mutates another user.
    public static void guardManagedTarget(User actor, User target) {
        if (actor.getRole() != Role.ADMIN
                && (target.getRole() == Role.ADMIN || target.getRole() == Role.PROJECT_MANAGER)) {
            throw ApiException.forbidden(
                    "Project managers cannot modify admin or project-manager accounts.");
        }
    }

    // parses an enum from whatever the client sent, case-insensitive; null/blank just gives null
    public static <E extends Enum<E>> E parseEnum(Class<E> type, String value) {
        if (value == null || value.isBlank()) return null;
        try {
            return Enum.valueOf(type, value.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            throw ApiException.badRequest("Invalid value '" + value + "' for " + type.getSimpleName());
        }
    }

    // pulls the logged-in user out of the security context (set by JwtAuthFilter)
    public static User currentUser() {
        Object principal = SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        if (principal instanceof User u) return u;
        throw ApiException.forbidden("Not authenticated");
    }
}
