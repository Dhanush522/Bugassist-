package dev.bugassist.service;

import dev.bugassist.domain.Bug;
import dev.bugassist.domain.BugStatus;
import dev.bugassist.domain.Project;
import dev.bugassist.domain.ProjectMembership;
import dev.bugassist.domain.Role;
import dev.bugassist.domain.User;
import dev.bugassist.repository.BugRepository;
import dev.bugassist.repository.ProjectMembershipRepository;
import dev.bugassist.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

// Tests for DeveloperSuggestionService - all three repos are mocked, no DB or Spring context needed.
class DeveloperSuggestionServiceTest {

    private UserRepository userRepo;
    private BugRepository bugRepo;
    private ProjectMembershipRepository membershipRepo;
    private DeveloperSuggestionService service;

    @BeforeEach
    void setUp() {
        userRepo = mock(UserRepository.class);
        bugRepo = mock(BugRepository.class);
        membershipRepo = mock(ProjectMembershipRepository.class);
        // Default: no project memberships unless a test says otherwise.
        when(membershipRepo.findByProject(any())).thenReturn(List.of());
        service = new DeveloperSuggestionService(userRepo, bugRepo, membershipRepo);
    }

    // --- helpers ---------------------------------------------------------

    private static User dev(String id, String name, String... skills) {
        User u = new User();
        u.setId(id);
        u.setName(name);
        u.setRole(Role.DEVELOPER);
        u.setSkills(new java.util.HashSet<>(Set.of(skills)));
        return u;
    }

    private static Project project(String id) {
        Project p = new Project();
        p.setId(id);
        return p;
    }

    private static Bug bug(String category, Project project) {
        Bug b = new Bug();
        b.setTitle("A reported problem");
        b.setCategory(category);
        b.setProject(project);
        return b;
    }

    private void load(User u, long open) {
        when(bugRepo.countByAssigneeAndStatusNotIn(eq(u), anyList())).thenReturn(open);
    }

    private void activeDevelopers(User... devs) {
        when(userRepo.findActiveByRole(Role.DEVELOPER)).thenReturn(new ArrayList<>(List.of(devs)));
    }

    private void membersOfProject(Project p, User... members) {
        List<ProjectMembership> ms = new ArrayList<>();
        for (User u : members) ms.add(new ProjectMembership(u, p));
        when(membershipRepo.findByProject(p)).thenReturn(ms);
    }

    // --- suggest() core scoring -----------------------------------------

    @Test
    @DisplayName("A skilled developer outranks an unskilled one")
    void skilledDeveloperRanksHigher() {
        User skilled = dev("s", "Skilled", "Payment");
        User plain = dev("p", "Plain", "UI");
        activeDevelopers(skilled, plain);
        load(skilled, 0);
        load(plain, 0);

        List<DeveloperSuggestionService.Suggestion> out = service.suggest(bug("Payment", null));

        assertEquals("s", out.get(0).developer().getId());
        assertTrue(out.get(0).score() > out.get(1).score());
    }

    @Test
    @DisplayName("Among equally skilled developers, the lighter workload ranks higher")
    void lighterWorkloadRanksHigher() {
        User light = dev("l", "Light", "Payment");
        User heavy = dev("h", "Heavy", "Payment");
        activeDevelopers(light, heavy);
        load(light, 0);
        load(heavy, 5);

        List<DeveloperSuggestionService.Suggestion> out = service.suggest(bug("Payment", null));

        assertEquals("l", out.get(0).developer().getId());
        assertTrue(out.get(0).score() > out.get(1).score());
    }

    @Test
    @DisplayName("The skillMatch flag is set only for a category match")
    void skillMatchFlagReflectsCategory() {
        User skilled = dev("s", "Skilled", "Payment");
        User plain = dev("p", "Plain", "UI");
        activeDevelopers(skilled, plain);
        load(skilled, 0);
        load(plain, 0);

        List<DeveloperSuggestionService.Suggestion> out = service.suggest(bug("Payment", null));

        DeveloperSuggestionService.Suggestion s = out.stream()
                .filter(x -> x.developer().getId().equals("s")).findFirst().orElseThrow();
        DeveloperSuggestionService.Suggestion p = out.stream()
                .filter(x -> x.developer().getId().equals("p")).findFirst().orElseThrow();
        assertTrue(s.skillMatch());
        assertFalse(p.skillMatch());
    }

    @Test
    @DisplayName("Suggestions are non-empty when developers exist and every confidence is within 0..100")
    void suggestionsNonEmptyAndConfidenceBounded() {
        User a = dev("a", "A", "Payment");
        User b = dev("b", "B", "UI");
        User c = dev("c", "C");
        activeDevelopers(a, b, c);
        load(a, 1);
        load(b, 3);
        load(c, 0);

        List<DeveloperSuggestionService.Suggestion> out = service.suggest(bug("Payment", null));

        assertEquals(3, out.size());
        for (DeveloperSuggestionService.Suggestion s : out) {
            assertTrue(s.confidence() >= 0 && s.confidence() <= 100,
                    "confidence out of range: " + s.confidence());
        }
    }

    @Test
    @DisplayName("No active developers yields an empty suggestion list")
    void noDevelopersYieldsEmpty() {
        when(userRepo.findActiveByRole(Role.DEVELOPER)).thenReturn(List.of());
        assertTrue(service.suggest(bug("Payment", null)).isEmpty());
    }

    // --- route() project-membership ordering ----------------------------

    @Test
    @DisplayName("Developers who are members of the bug's project are ordered first")
    void projectMembersOrderedFirst() {
        User outsiderSkilled = dev("out", "Outsider", "Payment"); // high score, NOT a member
        User memberPlain = dev("mem", "Member", "UI");            // lower score, IS a member
        Project p = project("P1");
        activeDevelopers(outsiderSkilled, memberPlain);
        load(outsiderSkilled, 0);
        load(memberPlain, 0);
        membersOfProject(p, memberPlain);

        DeveloperSuggestionService.Routing routing = service.route(bug("Payment", p));

        assertEquals("mem", routing.suggestions().get(0).developer().getId(),
                "a project member must be surfaced before a higher-scoring outsider");
    }

    @Test
    @DisplayName("Within the members group, the higher score ranks first")
    void withinMemberGroupHigherScoreFirst() {
        User memberSkilled = dev("ms", "MemberSkilled", "Payment");
        User memberPlain = dev("mp", "MemberPlain", "UI");
        Project p = project("P1");
        activeDevelopers(memberPlain, memberSkilled); // deliberately worst-first input order
        load(memberSkilled, 0);
        load(memberPlain, 0);
        membersOfProject(p, memberSkilled, memberPlain);

        DeveloperSuggestionService.Routing routing = service.route(bug("Payment", p));

        assertEquals("ms", routing.suggestions().get(0).developer().getId());
    }

    @Test
    @DisplayName("Members gain a 'Works on this project' reason")
    void memberGainsProjectReason() {
        User member = dev("mem", "Member", "Payment");
        Project p = project("P1");
        activeDevelopers(member);
        load(member, 0);
        membersOfProject(p, member);

        DeveloperSuggestionService.Routing routing = service.route(bug("Payment", p));

        assertTrue(routing.suggestions().get(0).reasons().stream()
                .anyMatch(r -> r.contains("Works on this project")));
    }

    @Test
    @DisplayName("With no memberships, ordering falls back to pure score order")
    void noMembershipsKeepsScoreOrder() {
        User skilled = dev("s", "Skilled", "Payment");
        User plain = dev("p", "Plain", "UI");
        Project pr = project("P1");
        activeDevelopers(skilled, plain);
        load(skilled, 0);
        load(plain, 0);
        // membershipRepo.findByProject returns empty (default) -> no reordering.

        DeveloperSuggestionService.Routing routing = service.route(bug("Payment", pr));

        assertEquals("s", routing.suggestions().get(0).developer().getId());
    }

    // --- route() anti-bounce triage decision ----------------------------

    @Test
    @DisplayName("A confident, skilled top match does not route to triage")
    void confidentMatchDoesNotRouteToTriage() {
        User skilled = dev("s", "Skilled", "Payment");
        User plain = dev("p", "Plain", "UI");
        activeDevelopers(skilled, plain);
        load(skilled, 0);
        load(plain, 4);

        DeveloperSuggestionService.Routing routing = service.route(bug("Payment", null));

        assertFalse(routing.routeToTriage());
        assertEquals("s", routing.suggestions().get(0).developer().getId());
    }

    @Test
    @DisplayName("No developers available routes to the triage queue")
    void noDevelopersRoutesToTriage() {
        when(userRepo.findActiveByRole(Role.DEVELOPER)).thenReturn(List.of());

        DeveloperSuggestionService.Routing routing = service.route(bug("Payment", null));

        assertTrue(routing.routeToTriage());
        assertTrue(routing.suggestions().isEmpty());
    }

    @Test
    @DisplayName("A weak, unskilled top match routes to triage rather than risk a bounce")
    void weakUnskilledMatchRoutesToTriage() {
        // Nobody is skilled in the bug's category, so the top match is a guess.
        User a = dev("a", "A", "UI");
        User b = dev("b", "B", "Reporting");
        activeDevelopers(a, b);
        load(a, 3);
        load(b, 3);

        DeveloperSuggestionService.Routing routing = service.route(bug("Payment", null));

        assertFalse(routing.suggestions().get(0).skillMatch());
        assertTrue(routing.routeToTriage());
    }
}
