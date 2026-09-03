package dev.bugassist.repository;

import dev.bugassist.domain.InviteCode;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

// Extra (company-ID onboarding): stores the single-use company IDs and does the atomic claim.
public interface InviteCodeRepository extends JpaRepository<InviteCode, String> {
    Optional<InviteCode> findByCodeAndUsedFalse(String code);
    List<InviteCode> findAllByOrderByCreatedAtDesc();

    // atomic single-use claim: flips used false->true in one statement and returns the
    // rows changed (1 = we got it, 0 = someone already claimed it). Stops two concurrent
    // sign-ups from both consuming the same code.
    @Modifying
    @Query("update InviteCode c set c.used = true, c.usedByEmail = :email " +
           "where c.code = :code and c.used = false")
    int claim(@Param("code") String code, @Param("email") String email);
}
