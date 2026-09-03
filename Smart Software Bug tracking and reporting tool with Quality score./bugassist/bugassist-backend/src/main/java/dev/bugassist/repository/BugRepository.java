package dev.bugassist.repository;

import dev.bugassist.domain.Bug;
import dev.bugassist.domain.BugStatus;
import dev.bugassist.domain.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

// the main bug store. most is core bug tracking, but the findDuplicateCandidates queries
// down below feed Essential 11 (admin duplicate linking) - only same-project, non-duplicate bugs.
public interface BugRepository extends JpaRepository<Bug, String> {

    List<Bug> findByReporterOrderByCreatedAtDesc(User reporter);

    List<Bug> findByAssigneeOrderByCreatedAtDesc(User assignee);

    List<Bug> findAllByOrderByCreatedAtDesc();

    // bugs for these project ids, newest first - empty set just means caller gets nothing back
    List<Bug> findByProject_IdInOrderByCreatedAtDesc(Collection<String> projectIds);

    long countByStatus(BugStatus status);

    long countByAssigneeAndStatusNotIn(User assignee, List<BugStatus> statuses);

    @Query("select b from Bug b where b.status <> dev.bugassist.domain.BugStatus.DUPLICATE " +
           "and b.id <> :excludeId")
    List<Bug> findDuplicateCandidates(@Param("excludeId") String excludeId);

    // same as above but only within one project - we never want to surface a "duplicate"
    // from a project the reporter isn't working in
    @Query("select b from Bug b where b.status <> dev.bugassist.domain.BugStatus.DUPLICATE " +
           "and b.id <> :excludeId and b.project.id = :projectId")
    List<Bug> findDuplicateCandidatesInProject(@Param("excludeId") String excludeId,
                                               @Param("projectId") String projectId);
}
