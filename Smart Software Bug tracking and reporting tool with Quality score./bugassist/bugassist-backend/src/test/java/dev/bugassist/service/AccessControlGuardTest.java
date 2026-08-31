package dev.bugassist.service;

import dev.bugassist.domain.MembershipAction;
import dev.bugassist.domain.Role;
import dev.bugassist.domain.User;
import dev.bugassist.exception.ApiException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.http.HttpStatus;

import static org.junit.jupiter.api.Assertions.*;

// Tests for the static helpers in ServiceSupport - the isManager check, the
// privilege-escalation guard, and lenient enum parsing. No context needed.
class AccessControlGuardTest {

    private User with(Role role) {
        return new User("N", "n@bugassist.dev", "hash", role);
    }

    // ---------- isManager ----------

    @ParameterizedTest
    @EnumSource(Role.class)
    @DisplayName("isManager is true only for ADMIN and PROJECT_MANAGER")
    void isManagerAcrossAllRoles(Role role) {
        boolean expected = role == Role.ADMIN || role == Role.PROJECT_MANAGER;
        assertEquals(expected, ServiceSupport.isManager(role));
    }

    // ---------- guardManagedTarget ----------

    @Test
    @DisplayName("a PROJECT_MANAGER may not act on an ADMIN account")
    void pmCannotActOnAdmin() {
        ApiException ex = assertThrows(ApiException.class,
                () -> ServiceSupport.guardManagedTarget(with(Role.PROJECT_MANAGER), with(Role.ADMIN)));
        assertEquals(HttpStatus.FORBIDDEN, ex.getStatus());
    }

    @Test
    @DisplayName("a PROJECT_MANAGER may not act on another PROJECT_MANAGER")
    void pmCannotActOnPm() {
        ApiException ex = assertThrows(ApiException.class,
                () -> ServiceSupport.guardManagedTarget(with(Role.PROJECT_MANAGER), with(Role.PROJECT_MANAGER)));
        assertEquals(HttpStatus.FORBIDDEN, ex.getStatus());
    }

    @Test
    @DisplayName("a PROJECT_MANAGER may act on a REPORTER")
    void pmMayActOnReporter() {
        assertDoesNotThrow(() -> ServiceSupport.guardManagedTarget(with(Role.PROJECT_MANAGER), with(Role.REPORTER)));
    }

    @Test
    @DisplayName("a PROJECT_MANAGER may act on a DEVELOPER")
    void pmMayActOnDeveloper() {
        assertDoesNotThrow(() -> ServiceSupport.guardManagedTarget(with(Role.PROJECT_MANAGER), with(Role.DEVELOPER)));
    }

    @Test
    @DisplayName("a PROJECT_MANAGER may act on a TESTER")
    void pmMayActOnTester() {
        assertDoesNotThrow(() -> ServiceSupport.guardManagedTarget(with(Role.PROJECT_MANAGER), with(Role.TESTER)));
    }

    @Test
    @DisplayName("an ADMIN may act on another ADMIN")
    void adminMayActOnAdmin() {
        assertDoesNotThrow(() -> ServiceSupport.guardManagedTarget(with(Role.ADMIN), with(Role.ADMIN)));
    }

    @Test
    @DisplayName("an ADMIN may act on a PROJECT_MANAGER")
    void adminMayActOnPm() {
        assertDoesNotThrow(() -> ServiceSupport.guardManagedTarget(with(Role.ADMIN), with(Role.PROJECT_MANAGER)));
    }

    @Test
    @DisplayName("an ADMIN may act on a REPORTER")
    void adminMayActOnReporter() {
        assertDoesNotThrow(() -> ServiceSupport.guardManagedTarget(with(Role.ADMIN), with(Role.REPORTER)));
    }

    // ---------- parseEnum ----------

    @Test
    @DisplayName("parseEnum accepts a valid lowercase value")
    void parseEnumValidLowercase() {
        assertEquals(MembershipAction.ADD, ServiceSupport.parseEnum(MembershipAction.class, "add"));
    }

    @Test
    @DisplayName("parseEnum trims and upper-cases mixed-case input")
    void parseEnumTrimsAndUppercases() {
        assertEquals(MembershipAction.REMOVE, ServiceSupport.parseEnum(MembershipAction.class, "  Remove "));
    }

    @Test
    @DisplayName("parseEnum returns null for a null value")
    void parseEnumNull() {
        assertNull(ServiceSupport.parseEnum(MembershipAction.class, null));
    }

    @Test
    @DisplayName("parseEnum returns null for a blank value")
    void parseEnumBlank() {
        assertNull(ServiceSupport.parseEnum(MembershipAction.class, "   "));
    }

    @Test
    @DisplayName("parseEnum throws 400 for an unrecognized value")
    void parseEnumInvalid() {
        ApiException ex = assertThrows(ApiException.class,
                () -> ServiceSupport.parseEnum(MembershipAction.class, "sideways"));
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
    }
}
