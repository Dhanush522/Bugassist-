package dev.bugassist.service;

import dev.bugassist.domain.Bug;
import dev.bugassist.domain.BugStatus;
import dev.bugassist.domain.ProjectMembership;
import dev.bugassist.domain.Role;
import dev.bugassist.domain.User;
import dev.bugassist.repository.BugRepository;
import dev.bugassist.repository.ProjectMembershipRepository;
import dev.bugassist.repository.UserRepository;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

// Ranks developers for a bug by skill match + current open workload, with reasons attached.
// Essential 12: rule-based triage engine (the developer-suggestion part)
// Desirable 4: each suggestion carries the reasons behind its score
// Extra (beyond the brief): project members get bumped to the top of the list
@Service
public class DeveloperSuggestionService {

    private static final List<BugStatus> CLOSED_STATES =
        List.of(BugStatus.RESOLVED, BugStatus.CLOSED, BugStatus.DUPLICATE);

    private final UserRepository userRepo;
    private final BugRepository bugRepo;
    private final ProjectMembershipRepository membershipRepo;

    public DeveloperSuggestionService(UserRepository userRepo, BugRepository bugRepo,
                                      ProjectMembershipRepository membershipRepo) {
        this.userRepo = userRepo;
        this.bugRepo = bugRepo;
        this.membershipRepo = membershipRepo;
    }

    public record Suggestion(User developer, int score, long openLoad,
                             List<String> reasons, boolean skillMatch, int confidence) { }

    // routing decision - a wrong auto-assignment is worse than none since reassigning
    // wastes whatever the first dev already investigated, so low-confidence cases go to triage instead
    public record Routing(List<Suggestion> suggestions, boolean routeToTriage, String reason) { }

    // Essential 12: ranks the devs and explains each score
    public List<Suggestion> suggest(Bug bug) {
        List<User> devs = userRepo.findActiveByRole(Role.DEVELOPER);
        if (devs.isEmpty()) return List.of();

        long maxLoad = 1;
        long[] loads = new long[devs.size()];
        for (int i = 0; i < devs.size(); i++) {
            loads[i] = bugRepo.countByAssigneeAndStatusNotIn(devs.get(i), CLOSED_STATES);
            maxLoad = Math.max(maxLoad, loads[i]);
        }

        // First pass: raw scores.
        record Raw(User dev, int score, long load, List<String> reasons, boolean skilled) { }
        List<Raw> raw = new ArrayList<>();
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

            raw.add(new Raw(d, score, loads[i], reasons, skilled));
        }
        raw.sort((a, b) -> Integer.compare(b.score(), a.score()));

        // Second pass: confidence from skill match and margin over the runner-up.
        List<Suggestion> out = new ArrayList<>();
        for (int i = 0; i < raw.size(); i++) {
            Raw r = raw.get(i);
            int confidence;
            if (i == 0) {
                int runnerUp = raw.size() > 1 ? raw.get(1).score() : 0;
                int margin = r.score() - runnerUp;
                int base = r.skilled() ? 60 : 25;
                confidence = clamp(base + margin);
            } else {
                confidence = clamp(r.score() - 10);
            }
            out.add(new Suggestion(r.dev(), r.score(), r.load(), r.reasons(), r.skilled(), confidence));
        }
        return out;
    }

    /** Suggestions plus the anti-bounce routing recommendation. */
    public Routing route(Bug bug) {
        List<Suggestion> suggestions = suggest(bug);
        if (suggestions.isEmpty()) {
            return new Routing(suggestions, true, "No developers available — route to the triage queue.");
        }
        // devs already on this project should show up first, then sorted by match score
        suggestions = orderByProjectMembership(bug, suggestions);
        Suggestion top = suggestions.get(0);
        if (!top.skillMatch() && top.confidence() < 45) {
            return new Routing(suggestions, true,
                "No developer clearly matches this bug's area (top confidence " + top.confidence()
                + "%). Route to triage rather than risk a costly reassignment.");
        }
        return new Routing(suggestions, false,
            "Confident match: " + top.developer().getName() + " (" + top.confidence() + "% confidence).");
    }

    // puts project members first (score order within each group), tags them with a reason why
    private List<Suggestion> orderByProjectMembership(Bug bug, List<Suggestion> suggestions) {
        if (bug.getProject() == null) return suggestions;

        Set<String> memberIds = new HashSet<>();
        for (ProjectMembership m : membershipRepo.findByProject(bug.getProject())) {
            if (m.getUser() != null) memberIds.add(m.getUser().getId());
        }
        if (memberIds.isEmpty()) return suggestions;

        List<Suggestion> annotated = new ArrayList<>();
        for (Suggestion s : suggestions) {
            if (memberIds.contains(s.developer().getId())) {
                List<String> reasons = new ArrayList<>(s.reasons());
                reasons.add("Works on this project");
                annotated.add(new Suggestion(s.developer(), s.score(), s.openLoad(),
                        reasons, s.skillMatch(), s.confidence()));
            } else {
                annotated.add(s);
            }
        }
        // members first, then descending score (stable sort keeps score order within each group)
        annotated.sort(Comparator
                .comparing((Suggestion s) -> !memberIds.contains(s.developer().getId()))
                .thenComparing(Comparator.comparingInt(Suggestion::score).reversed()));
        return annotated;
    }

    private static int clamp(int x) { return Math.max(5, Math.min(97, x)); }
}
