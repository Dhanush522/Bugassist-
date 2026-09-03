package dev.bugassist.service;

import dev.bugassist.domain.*;
import dev.bugassist.dto.StatsDtos.*;
import dev.bugassist.repository.BugRepository;
import dev.bugassist.repository.UserRepository;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static dev.bugassist.service.ServiceSupport.currentUser;

// Essential 10: dashboard (totals, open/resolved, bugs by priority, avg quality)
// Desirable 3: extended analytics (resolution time, fix rate, workload etc)
// this is where I crunch all the numbers for the two stats screens
@Service
public class DashboardService {

    private final BugRepository bugRepo;
    private final UserRepository userRepo;
    private final MissingInfoService missingInfoService;
    private final MembershipQueryService membershipQuery;

    public DashboardService(BugRepository bugRepo, UserRepository userRepo,
                            MissingInfoService missingInfoService,
                            MembershipQueryService membershipQuery) {
        this.bugRepo = bugRepo;
        this.userRepo = userRepo;
        this.missingInfoService = missingInfoService;
        this.membershipQuery = membershipQuery;
    }

    private boolean isOpen(Bug b) {
        return b.getStatus() != BugStatus.RESOLVED
            && b.getStatus() != BugStatus.CLOSED
            && b.getStatus() != BugStatus.DUPLICATE;
    }
    private boolean isResolved(Bug b) {
        return b.getStatus() == BugStatus.RESOLVED || b.getStatus() == BugStatus.CLOSED;
    }

    // Essential 10: the main dashboard numbers. admin sees the whole org,
    // everyone else only their own projects.
    public DashboardStats dashboard() {
        List<Bug> bugs = membershipQuery.accessibleBugs(currentUser());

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

    // Desirable 3: the extra analytics - avg resolution time, fix rate by priority,
    // duplicate rate, missing-info rate, developer workload, per-bug timing.
    // same role scoping: admin sees everything, others only their own projects
    // (and a dev only sees their own workload row, not anyone else's).
    public AnalyticsStats analytics() {
        User me = currentUser();
        boolean admin = ServiceSupport.isManager(me.getRole());
        List<Bug> bugs = membershipQuery.accessibleBugs(me);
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
        // ADMIN => every developer; a DEVELOPER => only their own row; other roles => none.
        List<User> devs = admin ? userRepo.findByRole(Role.DEVELOPER)
                : (me.getRole() == Role.DEVELOPER ? List.of(me) : List.of());
        for (User d : devs) {
            long open = bugs.stream()
                    .filter(b -> b.getAssignee() != null && b.getAssignee().getId().equals(d.getId()))
                    .filter(this::isOpen).count();
            long res = bugs.stream()
                    .filter(b -> b.getAssignee() != null && b.getAssignee().getId().equals(d.getId()))
                    .filter(this::isResolved).count();
            workload.put(d.getName(), new WorkloadEntry(open, res));
        }

        // Per-bug "time taken" — manager-only (ADMIN / PROJECT_MANAGER). A plain
        // DEVELOPER gets an empty list, so the timing table stays manager-only.
        // days = (resolved ? updatedAt : now) - createdAt; sorted longest-first.
        List<BugTimeDto> bugTimes = new ArrayList<>();
        if (admin) {
            Instant now = Instant.now();
            for (Bug b : bugs) {
                boolean resolved = isResolved(b);
                Instant end = resolved ? b.getUpdatedAt() : now;
                double days = Duration.between(b.getCreatedAt(), end).toHours() / 24.0;
                days = Math.round(days * 10) / 10.0;
                String ref = b.getProject().getProjectKey() + "-"
                        + b.getId().substring(Math.max(0, b.getId().length() - 4));
                bugTimes.add(new BugTimeDto(b.getId(), ref, b.getTitle(),
                        b.getStatus().name(), days, !resolved));
            }
            bugTimes.sort((x, y) -> Double.compare(y.days(), x.days()));
        }

        return new AnalyticsStats(avgResolution, dupRate, missingRate, avgQuality,
                fixRate, byCategory, workload, bugTimes);
    }

    private static String pretty(String enumName) {
        String n = enumName.toLowerCase();
        return Character.toUpperCase(n.charAt(0)) + n.substring(1);
    }
}
