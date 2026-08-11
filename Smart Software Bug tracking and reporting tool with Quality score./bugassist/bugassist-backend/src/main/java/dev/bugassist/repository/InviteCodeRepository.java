package dev.bugassist.repository;

import dev.bugassist.domain.InviteCode;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface InviteCodeRepository extends JpaRepository<InviteCode, String> {
    Optional<InviteCode> findByCodeAndUsedFalse(String code);
    List<InviteCode> findAllByOrderByCreatedAtDesc();
}
