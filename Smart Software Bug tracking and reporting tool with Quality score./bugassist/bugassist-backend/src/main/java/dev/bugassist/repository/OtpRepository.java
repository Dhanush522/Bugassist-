package dev.bugassist.repository;

import dev.bugassist.domain.OtpPurpose;
import dev.bugassist.domain.OtpToken;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface OtpRepository extends JpaRepository<OtpToken, String> {

    /** The most recent still-usable code for an email + purpose. */
    Optional<OtpToken> findTopByEmailIgnoreCaseAndPurposeAndConsumedFalseOrderByCreatedAtDesc(
            String email, OtpPurpose purpose);
}
