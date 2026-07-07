package dev.bugassist.service;

import dev.bugassist.domain.*;
import dev.bugassist.dto.StatsDtos.*;
import dev.bugassist.repository.BugRepository;
import dev.bugassist.repository.UserRepository;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static dev.bugassist.service.ServiceSupport.currentUser;

@Service
public class DashboardService {

    private final BugRepository bugRepo;
    private final UserRepository userRepo;
    private final MissingInfoService missingInfoService;

    public DashboardService(BugRepository bugRepo, UserRepository userRepo,
                            MissingInfoService missingInfoService) {
        this.bugRepo = bugRepo;
        this.userRepo = userRepo;
        this.missingInfoService = missingInfoService;
    }

    private boolean isOpen(Bug b) {
        return b.getStatus() != BugStatus.RESOLVED
            && b.getStatus() != BugStatus.CLOSED
            && b.getStatus() != BugStatus.DUPLICATE;
    }
    private boolean isResolved(Bug b) {
        return b.getStatus() == BugStatus.RESOLVED || b.getStatus() == BugStatus.CLOSED;
    }

    /** Dashboard stats scoped by role (reporters see only their own). */
    public DashboardStats dashboard() {
        User me = currentUser();
        List<Bug> bugs = me.getRole() == Role.REPORTER
                ? bugRepo.findByReporterOrderByCreatedAtDesc(me)
                : bugRepo.findAllByOrderByCreatedAtDesc();

        long total = bugs.size();
        long open = bugs.stream().filter(this::isOpen).count();
        long resolved = bugs.stream().filter(this::isResolved).count();
        long duplicate = bugs.stream().filter(b -> b.getStatus() == BugStatus.DUPLICATE).count();
        int avgQuality = total == 0 ? 0 :
                (int) Math.round(bugs.stream().mapToInt(Bug::getQuality).average().orElse(0));

        Map<String, Long> byPriority = new LinkedHashMap<>();
        for (Priority p : Priority.values()) {
            byPriority.put(pretty(p.name()),
                    bugs.stream().filter(b -> b.getPriority() == p).count());
        }
        long missing = bugs.stream()
                .filter(b -> !missingInfoService.missingRecommended(b).isEmpty()).count();
        int missingRate = total == 0 ? 0 : (int) Math.round(missing * 100.0 / total);

        return new DashboardStats(total, open, resolved, duplicate, avgQuality, byPriority, missingRate);
    }

    /** Detailed analytics (desirable req #3). */
    public AnalyticsStats analytics() {
        List<Bug> bugs = bugRepo.findAll();
        long total = bugs.size();

        List<Bug> resolvedBugs = bugs.stream().filter(this::isResolved).toList();
        double avgResolution = resolvedBugs.isEmpty() ? 0 :
                resolvedBugs.stream()
                        .mapToDouble(b -> Duration.between(b.getCreatedAt(), b.getUpdatedAt()).toHours() / 24.0)
                        .average().orElse(0);
        avgResolution = Math.round(avgResolution * 10) / 10.0;

        long dup = bugs.stream().filter(b -> b.getStatus() == BugStatus.DUPLICATE).count();
        int dupRate = total == 0 ? 0 : (int) Math.round(dup * 100.0 / total);

        long missing = bugs.stream()
                .filter(b -> !missingInfoService.missingRecommended(b).isEmpty()).count();
        int missingRate = total == 0 ? 0 : (int) Math.round(missing * 100.0 / total);

        int avgQuality = total == 0 ? 0 :
                (int) Math.round(bugs.stream().mapToInt(Bug::getQuality).average().orElse(0));

        Map<String, Integer> fixRate = new LinkedHashMap<>();
        for (Priority p : Priority.values()) {
            long all = bugs.stream().filter(b -> b.getPriority() == p).count();
            long fixed = bugs.stream().filter(b -> b.getPriority() == p && isResolved(b)).count();
            fixRate.put(pretty(p.name()), all == 0 ? 0 : (int) Math.round(fixed * 100.0 / all));
        }

        Map<String, Long> byCategory = new LinkedHashMap<>();
        bugs.stream().filter(b -> b.getCategory() != null && !b.getCategory().isBlank())
                .forEach(b -> byCategory.merge(b.getCategory(), 1L, Long::sum));

        Map<String, WorkloadEntry> workload = new LinkedHashMap<>();
        for (User d : userRepo.findByRole(Role.DEVELOPER)) {
            long open = bugs.stream()
                    .filter(b -> b.getAssignee() != null && b.getAssignee().getId().equals(d.getId()))
                    .filter(this::isOpen).count();
            long res = bugs.stream()
                    .filter(b -> b.getAssignee() != null && b.getAssignee().getId().equals(d.getId()))
                    .filter(this::isResolved).count();
            workload.put(d.getName(), new WorkloadEntry(open, res));
        }

        return new AnalyticsStats(avgResolution, dupRate, missingRate, avgQuality,
                fixRate, byCategory, workload);
    }

    private static String pretty(String enumName) {
        String n = enumName.toLowerCase();
        return Character.toUpperCase(n.charAt(0)) + n.substring(1);
    }
}
