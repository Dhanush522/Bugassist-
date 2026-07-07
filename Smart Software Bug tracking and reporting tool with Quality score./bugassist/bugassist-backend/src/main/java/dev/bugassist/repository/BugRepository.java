package dev.bugassist.repository;

import dev.bugassist.domain.Bug;
import dev.bugassist.domain.BugStatus;
import dev.bugassist.domain.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface BugRepository extends JpaRepository<Bug, String> {

    List<Bug> findByReporterOrderByCreatedAtDesc(User reporter);

    List<Bug> findByAssigneeOrderByCreatedAtDesc(User assignee);

    List<Bug> findAllByOrderByCreatedAtDesc();

    long countByStatus(BugStatus status);

    long countByAssigneeAndStatusNotIn(User assignee, List<BugStatus> statuses);

    @Query("select b from Bug b where b.status <> dev.bugassist.domain.BugStatus.DUPLICATE " +
           "and b.id <> :excludeId")
    List<Bug> findDuplicateCandidates(@Param("excludeId") String excludeId);
}
