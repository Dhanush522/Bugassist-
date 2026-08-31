package dev.bugassist.service;

import dev.bugassist.domain.Bug;
import dev.bugassist.domain.BugStatus;
import dev.bugassist.domain.Project;
import dev.bugassist.repository.BugRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

// Tests for DuplicateDetectionService - repo mocked with a small hand-built pool,
// embeddings and pgvector turned off so only the TF-IDF + boost path runs.
class DuplicateDetectionServiceTest {

    private BugRepository bugRepo;
    private EmbeddingService embeddingService;
    private PgVectorStore pgVectorStore;
    private DuplicateDetectionService service;

    @BeforeEach
    void setUp() {
        bugRepo = mock(BugRepository.class);
        embeddingService = mock(EmbeddingService.class);
        pgVectorStore = mock(PgVectorStore.class);
        // Deterministic path only: no embeddings, no pgvector.
        when(embeddingService.isEnabled()).thenReturn(false);
        when(pgVectorStore.isAvailable()).thenReturn(false);
        service = new DuplicateDetectionService(bugRepo, new NlpSupport(), embeddingService, pgVectorStore);
    }

    // --- helpers ---------------------------------------------------------

    private static Bug bug(String id, String title, String desc) {
        Bug b = new Bug();
        b.setId(id);
        b.setTitle(title);
        b.setDescription(desc);
        b.setStatus(BugStatus.NEW);
        return b;
    }

    private static Project project(String id) {
        Project p = new Project();
        p.setId(id);
        return p;
    }

    // --- findDuplicates --------------------------------------------------

    @Test
    @DisplayName("A near-identical report is surfaced as a high-similarity match")
    void nearIdenticalRanksAsHighMatch() {
        Bug candidate = bug(null,
                "Checkout fails with a server error when paying by card",
                "The payment gateway returns a 500 error and no order is created");
        candidate.setProject(project("P1"));
        Bug dup = bug("d1",
                "Checkout fails with a server error when paying by card",
                "Payment gateway returns 500 and no order gets created");
        when(bugRepo.findDuplicateCandidatesInProject(anyString(), anyString())).thenReturn(List.of(dup));

        List<DuplicateDetectionService.Match> matches = service.findDuplicates(candidate);

        assertFalse(matches.isEmpty(), "expected the near-identical report to be returned");
        assertEquals("d1", matches.get(0).bug().getId());
        assertTrue(matches.get(0).similarity() > 0.6,
                "near-identical similarity should be high, was " + matches.get(0).similarity());
    }

    @Test
    @DisplayName("An unrelated report is not returned as a duplicate")
    void unrelatedReportNotReturned() {
        Bug candidate = bug(null,
                "Checkout fails with a server error when paying by card",
                "The payment gateway returns a 500 error and no order is created");
        candidate.setProject(project("P1"));
        Bug unrelated = bug("u1",
                "Profile avatar image is blurry on the settings page",
                "The uploaded picture looks pixelated in the sidebar");
        when(bugRepo.findDuplicateCandidatesInProject(anyString(), anyString())).thenReturn(List.of(unrelated));

        List<DuplicateDetectionService.Match> matches = service.findDuplicates(candidate);

        assertTrue(matches.isEmpty(), "unrelated report must be below threshold and not surfaced");
    }

    @Test
    @DisplayName("Results are ranked by descending similarity, best first")
    void resultsSortedDescending() {
        Bug candidate = bug(null,
                "Checkout fails with a server error when paying by card, no order created",
                "");
        candidate.setProject(project("P1"));
        Bug high = bug("high",
                "Checkout fails with server error paying by card and order is not created", "");
        Bug medium = bug("medium",
                "Checkout server error appears sometimes when the card is declined", "");
        Bug unrelated = bug("unrelated",
                "Profile avatar picture looks blurry in the sidebar", "");
        when(bugRepo.findDuplicateCandidatesInProject(anyString(), anyString()))
                .thenReturn(List.of(medium, unrelated, high));

        List<DuplicateDetectionService.Match> matches = service.findDuplicates(candidate);

        assertFalse(matches.isEmpty());
        assertEquals("high", matches.get(0).bug().getId(), "best match should rank first");
        for (int i = 1; i < matches.size(); i++) {
            assertTrue(matches.get(i - 1).similarity() >= matches.get(i).similarity(),
                    "matches must be sorted descending by similarity");
        }
        // The unrelated report must never appear.
        assertTrue(matches.stream().noneMatch(m -> m.bug().getId().equals("unrelated")));
    }

    @Test
    @DisplayName("At most four matches are returned even when many candidates match")
    void resultsCappedAtFour() {
        Bug candidate = bug(null,
                "Checkout fails with a server error when paying by card", "");
        candidate.setProject(project("P1"));
        List<Bug> pool = List.of(
                bug("c1", "Checkout fails with a server error when paying by card", ""),
                bug("c2", "Checkout fails with a server error paying by card", ""),
                bug("c3", "Checkout server error when paying by card fails", ""),
                bug("c4", "Card payment checkout fails with server error", ""),
                bug("c5", "Checkout fails server error card payment", ""),
                bug("c6", "Server error on checkout when paying with a card", ""));
        when(bugRepo.findDuplicateCandidatesInProject(anyString(), anyString())).thenReturn(pool);

        List<DuplicateDetectionService.Match> matches = service.findDuplicates(candidate);

        assertTrue(matches.size() <= 4, "result list must be capped at four, was " + matches.size());
        assertFalse(matches.isEmpty());
    }

    @Test
    @DisplayName("Bugs already marked DUPLICATE are excluded from the pool")
    void duplicateStatusExcludedFromResults() {
        Bug candidate = bug(null,
                "Checkout fails with a server error when paying by card", "");
        candidate.setProject(project("P1"));
        Bug alreadyDup = bug("dupflag",
                "Checkout fails with a server error when paying by card", "");
        alreadyDup.setStatus(BugStatus.DUPLICATE);
        when(bugRepo.findDuplicateCandidatesInProject(anyString(), anyString())).thenReturn(List.of(alreadyDup));

        List<DuplicateDetectionService.Match> matches = service.findDuplicates(candidate);

        assertTrue(matches.isEmpty(), "DUPLICATE-status bugs must never be offered as matches");
    }

    @Test
    @DisplayName("An empty candidate pool yields no matches")
    void emptyPoolReturnsEmpty() {
        when(bugRepo.findDuplicateCandidatesInProject(anyString(), anyString())).thenReturn(List.of());
        Bug candidate = bug(null, "anything", "here");
        candidate.setProject(project("P1"));
        assertTrue(service.findDuplicates(candidate).isEmpty());
    }

    @Test
    @DisplayName("A candidate with no project never fishes for duplicates across projects")
    void noProjectReturnsEmpty() {
        Bug candidate = bug(null, "Checkout fails with a server error when paying by card", "");
        // no project set on purpose
        assertTrue(service.findDuplicates(candidate).isEmpty(),
                "with no project we must not search the whole corpus");
        verify(bugRepo, never()).findDuplicateCandidates(anyString());
        verify(bugRepo, never()).findDuplicateCandidatesInProject(anyString(), anyString());
    }

    @Test
    @DisplayName("Duplicate search is scoped to the candidate's own project id")
    void searchesOnlyWithinCandidateProject() {
        Bug candidate = bug(null, "Checkout fails with a server error when paying by card", "");
        candidate.setProject(project("SHOP"));
        when(bugRepo.findDuplicateCandidatesInProject(anyString(), anyString())).thenReturn(List.of());

        service.findDuplicates(candidate);

        // it must ask only for SHOP's bugs, never the cross-project query
        verify(bugRepo).findDuplicateCandidatesInProject(anyString(), eq("SHOP"));
        verify(bugRepo, never()).findDuplicateCandidates(anyString());
    }

    // --- similarity(Bug, Bug) -------------------------------------------

    @Test
    @DisplayName("similarity(a, a) of an identical report pair is maximal")
    void similarityOfIdenticalIsHigh() {
        Bug a = bug("a", "Checkout fails with a server error when paying by card",
                "Payment gateway returns 500 and no order is created");
        double sim = service.similarity(a, a);
        assertTrue(sim > 0.99, "identical text should yield ~1.0 similarity, was " + sim);
    }

    @Test
    @DisplayName("A near-identical pair scores high through similarity()")
    void nearIdenticalPairSimilarityHigh() {
        Bug a = bug("a", "Checkout fails with a server error when paying by card",
                "Payment gateway returns 500 and no order is created");
        Bug b = bug("b", "Checkout fails with a server error when paying by card",
                "Payment gateway returns 500 and order is not created");
        assertTrue(service.similarity(a, b) > 0.6);
    }

    @Test
    @DisplayName("An unrelated pair scores below the duplicate threshold")
    void unrelatedPairBelowThreshold() {
        Bug a = bug("a", "Checkout fails with a server error when paying by card", "");
        Bug b = bug("b", "Profile avatar image is blurry on the settings page", "");
        assertTrue(service.similarity(a, b) < 0.18,
                "unrelated pair should be below 0.18, was " + service.similarity(a, b));
    }

    @Test
    @DisplayName("Sharing the same project raises the blended similarity")
    void sameProjectBoostRaisesSimilarity() {
        Bug base1 = bug("a", "Login button unresponsive on the mobile navigation bar", "");
        Bug base2 = bug("b", "Login form rejects the correct password on submit", "");
        double without = service.similarity(base1, base2);

        Bug p1 = bug("a", "Login button unresponsive on the mobile navigation bar", "");
        Bug p2 = bug("b", "Login form rejects the correct password on submit", "");
        p1.setProject(project("P1"));
        p2.setProject(project("P1"));
        double withProject = service.similarity(p1, p2);

        assertTrue(withProject > without,
                "same-project boost should raise similarity (" + without + " -> " + withProject + ")");
    }

    @Test
    @DisplayName("Sharing the same category raises the blended similarity")
    void sameCategoryBoostRaisesSimilarity() {
        Bug base1 = bug("a", "Login button unresponsive on the mobile navigation bar", "");
        Bug base2 = bug("b", "Login form rejects the correct password on submit", "");
        double without = service.similarity(base1, base2);

        Bug c1 = bug("a", "Login button unresponsive on the mobile navigation bar", "");
        Bug c2 = bug("b", "Login form rejects the correct password on submit", "");
        c1.setCategory("Authentication");
        c2.setCategory("Authentication");
        double withCategory = service.similarity(c1, c2);

        assertTrue(withCategory > without,
                "same-category boost should raise similarity (" + without + " -> " + withCategory + ")");
    }

    @Test
    @DisplayName("Similarity is symmetric for the same pair")
    void similaritySymmetric() {
        Bug a = bug("a", "Checkout fails with a server error when paying by card",
                "Payment gateway returns 500");
        Bug b = bug("b", "Search returns no results for a valid query on the storefront",
                "The results list stays empty");
        assertEquals(service.similarity(a, b), service.similarity(b, a), 1e-9);
    }
}
