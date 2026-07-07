package dev.bugassist.service;

import dev.bugassist.domain.Bug;
import dev.bugassist.domain.BugStatus;
import dev.bugassist.domain.Role;
import dev.bugassist.domain.User;
import dev.bugassist.repository.BugRepository;
import dev.bugassist.repository.UserRepository;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

/**
 * Rule Engine 4 — Developer suggestion (essential req #12, desirable #4).
 * Scores each developer by skill match with the bug category and current
 * open workload, returning a ranked list with per-developer reasons.
 */
@Service
public class DeveloperSuggestionService {

    private static final List<BugStatus> CLOSED_STATES =
        List.of(BugStatus.RESOLVED, BugStatus.CLOSED, BugStatus.DUPLICATE);

    private final UserRepository userRepo;
    private final BugRepository bugRepo;

    public DeveloperSuggestionService(UserRepository userRepo, BugRepository bugRepo) {
        this.userRepo = userRepo;
        this.bugRepo = bugRepo;
    }

    public record Suggestion(User developer, int score, long openLoad, List<String> reasons) { }

    public List<Suggestion> suggest(Bug bug) {
        List<User> devs = userRepo.findByRole(Role.DEVELOPER);
        if (devs.isEmpty()) return List.of();

        long maxLoad = 1;
        long[] loads = new long[devs.size()];
        for (int i = 0; i < devs.size(); i++) {
            loads[i] = bugRepo.countByAssigneeAndStatusNotIn(devs.get(i), CLOSED_STATES);
            maxLoad = Math.max(maxLoad, loads[i]);
        }

        List<Suggestion> out = new ArrayList<>();
        for (int i = 0; i < devs.size(); i++) {
            User d = devs.get(i);
            int score = 0;
            List<String> reasons = new ArrayList<>();

            boolean skilled = bug.getCategory() != null && d.getSkills().contains(bug.getCategory());
            if (skilled) {
                score += 50;
                reasons.add("Skilled in " + bug.getCategory() + " (+50)");
            } else if (!d.getSkills().isEmpty()) {
                reasons.add("No direct category match");
            }

            int loadScore = Math.round((1 - loads[i] / (float) maxLoad) * 30);
            score += loadScore;
            reasons.add("Workload " + loads[i] + " open (+" + loadScore + ")");

            out.add(new Suggestion(d, score, loads[i], reasons));
        }
        out.sort((a, b) -> Integer.compare(b.score(), a.score()));
        return out;
    }
}
