package dev.bugassist.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.sql.Connection;

// Extra: self-heal stale enum CHECK constraints on Postgres.
// Hibernate 6 turns each @Enumerated(STRING) column into a check(col in (...)) constraint, and
// ddl-auto=update never WIDENS an existing one. So a database created before I added the TESTER /
// PROJECT_MANAGER roles (or the RESET_PASSWORD OTP purpose) still has the OLD list, and saving a
// new value 500s - which is what bit a teammate whose DB was built from an earlier version.
// This just drops and re-adds those constraints with every value the enum currently has, on
// startup. Idempotent, Postgres-only (H2 is skipped), and it never breaks boot.
@Component
@Order(1)   // run before DataSeeder just in case
public class SchemaConstraintFix implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(SchemaConstraintFix.class);

    private final JdbcTemplate jdbc;
    private final DataSource dataSource;

    public SchemaConstraintFix(JdbcTemplate jdbc, DataSource dataSource) {
        this.jdbc = jdbc;
        this.dataSource = dataSource;
    }

    @Override
    public void run(String... args) {
        if (!isPostgres()) return;   // only Postgres builds these check constraints
        widen("users", "users_role_check", "role",
                "'REPORTER','DEVELOPER','TESTER','PROJECT_MANAGER','ADMIN'");
        widen("otp_tokens", "otp_tokens_purpose_check", "purpose",
                "'VERIFY_EMAIL','LOGIN_2FA','RESET_PASSWORD'");
    }

    private boolean isPostgres() {
        try (Connection c = dataSource.getConnection()) {
            String name = c.getMetaData().getDatabaseProductName();
            return name != null && name.toLowerCase().contains("postgresql");
        } catch (Exception e) {
            return false;
        }
    }

    private void widen(String table, String constraint, String column, String values) {
        try {
            jdbc.execute("ALTER TABLE " + table + " DROP CONSTRAINT IF EXISTS " + constraint);
            jdbc.execute("ALTER TABLE " + table + " ADD CONSTRAINT " + constraint
                    + " CHECK (" + column + " IN (" + values + "))");
        } catch (Exception e) {
            // never let this stop the app from starting
            log.warn("Could not refresh {} on {}: {}", constraint, table, e.getMessage());
        }
    }
}
