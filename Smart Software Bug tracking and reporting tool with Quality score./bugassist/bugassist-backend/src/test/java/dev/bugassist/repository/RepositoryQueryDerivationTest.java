package dev.bugassist.repository;

import dev.bugassist.domain.Notification;
import dev.bugassist.domain.OtpPurpose;
import dev.bugassist.domain.Role;
import dev.bugassist.domain.User;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.test.context.ActiveProfiles;

import static org.junit.jupiter.api.Assertions.*;

// Boots the real JPA layer (H2) so Spring Data actually parses every repository's derived-query
// method against the entities. A mismatched method name (e.g. a field that doesn't exist) fails
// the whole context here - which is exactly what plain mocked unit tests can't catch.
@DataJpaTest
@ActiveProfiles("h2")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class RepositoryQueryDerivationTest {

    @Autowired private TestEntityManager em;
    @Autowired private NotificationRepository notifications;
    @Autowired private OtpRepository otps;

    @Test
    @DisplayName("Every repository's query methods parse and run (context loads)")
    void contextLoads() {
        // reaching here at all means all 12 repositories' query methods were parsed successfully
        assertNotNull(notifications);
        assertNotNull(otps);
    }

    @Test
    @DisplayName("Notification unread-count / list / mark-all-read actually work end to end")
    void notificationQueriesRun() {
        User u = new User("Nora", "nora@x.com", "hash", Role.REPORTER);
        em.persist(u);
        notifications.save(new Notification(u, "You were assigned a bug", "/bugs"));
        notifications.save(new Notification(u, "Another one", "/bugs"));
        em.flush();

        assertEquals(2, notifications.countByRecipientAndReadFlagFalse(u));
        assertEquals(2, notifications.findTop50ByRecipientOrderByCreatedAtDesc(u).size());

        int marked = notifications.markAllRead(u);
        em.clear();
        assertEquals(2, marked);
        assertEquals(0, notifications.countByRecipientAndReadFlagFalse(u), "all should be read now");
    }

    @Test
    @DisplayName("OTP bulk-invalidate query runs")
    void otpInvalidateRuns() {
        // just needs to parse + execute without error
        assertEquals(0, otps.invalidateActive("nobody@x.com", OtpPurpose.LOGIN_2FA));
    }
}
