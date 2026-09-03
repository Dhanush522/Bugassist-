package dev.bugassist.repository;

import dev.bugassist.domain.OtpPurpose;
import dev.bugassist.domain.OtpToken;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

// Extra (OTP verification + 2FA): finds the live code for an email/purpose and burns old ones.
public interface OtpRepository extends JpaRepository<OtpToken, String> {

    // latest unused code for this email + purpose combo
    Optional<OtpToken> findTopByEmailIgnoreCaseAndPurposeAndConsumedFalseOrderByCreatedAtDesc(
            String email, OtpPurpose purpose);

    // burn every still-active code for this email + purpose in one shot - used when a new
    // code is issued so an older (resent-over) code can't be reused later
    @Modifying
    @Query("update OtpToken t set t.consumed = true " +
           "where t.email = :email and t.purpose = :purpose and t.consumed = false")
    int invalidateActive(@Param("email") String email, @Param("purpose") OtpPurpose purpose);
}
