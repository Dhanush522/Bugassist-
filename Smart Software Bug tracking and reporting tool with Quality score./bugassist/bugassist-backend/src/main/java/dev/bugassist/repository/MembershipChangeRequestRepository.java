package dev.bugassist.repository;

import dev.bugassist.domain.MembershipChangeRequest;
import dev.bugassist.domain.MembershipStatus;
import dev.bugassist.domain.Project;
import dev.bugassist.domain.User;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface MembershipChangeRequestRepository extends JpaRepository<MembershipChangeRequest, String> {
    List<MembershipChangeRequest> findByTargetUserOrderByCreatedAtDesc(User targetUser);
    List<MembershipChangeRequest> findByProjectOrderByCreatedAtDesc(Project project);
    List<MembershipChangeRequest> findByTargetUserAndStatus(User targetUser, MembershipStatus status);
}
