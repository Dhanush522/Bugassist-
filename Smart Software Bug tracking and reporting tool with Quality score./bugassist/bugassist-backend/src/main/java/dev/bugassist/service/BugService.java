package dev.bugassist.service;

import dev.bugassist.domain.*;
import dev.bugassist.dto.BugDtos;
import dev.bugassist.dto.BugDtos.*;
import dev.bugassist.exception.ApiException;
import dev.bugassist.exception.MissingInfoException;
import dev.bugassist.repository.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.time.Instant;
import java.util.List;

import static dev.bugassist.service.ServiceSupport.currentUser;
import static dev.bugassist.service.ServiceSupport.parseEnum;

// the big one - the whole bug lifecycle lives here and it wires all the triage services
// together. Touches most of the essentials, so each method is tagged with its own below.
// Essential 5/6/7: create a report (validate, score, prioritise)
// Essential 8: list / get / search    Essential 9: status workflow
// Essential 10: comments    Essential 11: duplicate linking    Essential 12: triage
@Service
public class BugService {

    private final BugRepository bugRepo;
    private final UserRepository userRepo;
    private final ProjectService projectService;
    private final QualityScoreService qualityService;
    private final MissingInfoService missingInfoService;
    private final PriorityClassificationService priorityService;
    private final DuplicateDetectionService duplicateService;
    private final DeveloperSuggestionService suggestionService;
    private final InterviewService interviewService;
    private final ContrastiveTriageService contrastiveService;
    private final AiTextService aiTextService;
    private final StorageService storageService;
    private final AttachmentRepository attachmentRepo;
    private final MailService mailService;
    private final EmbeddingService embeddingService;
    private final PgVectorStore pgVectorStore;
    private final PriorityClassifierService priorityClassifier;
    private final MembershipQueryService membershipQuery;
    private final GibberishGuard gibberishGuard;
    private final NotificationService notificationService;

    /** Reject reports whose prose is mostly gibberish/placeholder text. */
    @Value("${bugassist.gibberish.block:true}")
    private boolean gibberishBlock;

    // which priority engine to use on submit: "rules" (default) or "ml" (trained classifier)
    @Value("${bugassist.priority.model:rules}")
    private String priorityModel;

    public BugService(BugRepository bugRepo, UserRepository userRepo, ProjectService projectService,
                      QualityScoreService qualityService, MissingInfoService missingInfoService,
                      PriorityClassificationService priorityService,
                      DuplicateDetectionService duplicateService,
                      DeveloperSuggestionService suggestionService,
                      InterviewService interviewService,
                      ContrastiveTriageService contrastiveService,
                      AiTextService aiTextService,
                      StorageService storageService,
                      AttachmentRepository attachmentRepo,
                      MailService mailService,
                      EmbeddingService embeddingService,
                      PgVectorStore pgVectorStore,
                      PriorityClassifierService priorityClassifier,
                      MembershipQueryService membershipQuery,
                      GibberishGuard gibberishGuard,
                      NotificationService notificationService) {
        this.bugRepo = bugRepo;
        this.userRepo = userRepo;
        this.projectService = projectService;
        this.qualityService = qualityService;
        this.missingInfoService = missingInfoService;
        this.priorityService = priorityService;
        this.duplicateService = duplicateService;
        this.suggestionService = suggestionService;
        this.interviewService = interviewService;
        this.contrastiveService = contrastiveService;
        this.aiTextService = aiTextService;
        this.storageService = storageService;
        this.attachmentRepo = attachmentRepo;
        this.mailService = mailService;
        this.embeddingService = embeddingService;
        this.pgVectorStore = pgVectorStore;
        this.priorityClassifier = priorityClassifier;
        this.membershipQuery = membershipQuery;
        this.gibberishGuard = gibberishGuard;
        this.notificationService = notificationService;
    }

    private String embedText(Bug b) {
        return trim(b.getTitle()) + " " + trim(b.getDescription()) + " " + trim(b.getSteps());
    }

    /** Store a bug's embedding in pgvector when both are enabled (safe no-op otherwise). */
    private void indexEmbedding(Bug bug) {
        if (pgVectorStore.isAvailable() && embeddingService.isEnabled()) {
            float[] e = embeddingService.embed(embedText(bug));
            if (e != null) pgVectorStore.upsert(bug.getId(), e);
        }
    }

    // Optional (stretch): admin job to backfill pgvector embeddings for every bug. Returns the count.
    @Transactional(readOnly = true)
    public int reindexEmbeddings() {
        requireAdmin();
        if (!pgVectorStore.isAvailable() || !embeddingService.isEnabled()) return 0;
        int n = 0;
        for (Bug b : bugRepo.findAll()) {
            float[] e = embeddingService.embed(embedText(b));
            if (e != null) { pgVectorStore.upsert(b.getId(), e); n++; }
        }
        return n;
    }

    private void notify(User to, String subject, String body) {
        if (to != null && to.getEmail() != null) mailService.send(to.getEmail(), subject, body);
    }

    // ---------- creation ----------
    // Essential 5/6/7: the whole submit path - project access check, missing-info gate,
    // gibberish reject, then quality score + priority before it saves
    // Extra (beyond the brief): the members-first project access check + gibberish strike
    @Transactional
    public BugDto create(CreateBugRequest req) {
        User me = currentUser();
        if (me.isBlocked()) {
            throw ApiException.forbidden("Your account has been blocked due to repeated invalid reports. Please contact an administrator.");
        }
        Project project = projectService.require(req.projectId());
        // Issue 07 — a non-admin may only report into a project they are a member of.
        if (me.getRole() != Role.ADMIN && !membershipQuery.canAccessProject(me, project.getId())) {
            throw ApiException.forbidden("You can only report bugs in projects you are a member of.");
        }

        Bug bug = new Bug();
        bug.setProject(project);
        bug.setReporter(me);
        bug.setTitle(trim(req.title()));
        bug.setDescription(trim(req.description()));
        bug.setSteps(trim(req.steps()));
        bug.setExpected(trim(req.expected()));
        bug.setActual(trim(req.actual()));
        bug.setBrowser(trim(req.browser()));
        bug.setDevice(trim(req.device()));
        bug.setCategory(trim(req.category()));
        bug.setSeverity(parseEnum(Severity.class, req.severity()));
        bug.setFrequency(parseEnum(Frequency.class, req.frequency()));
        bug.setLogs(trim(req.logs()));
        bug.setReportMode("GENERAL".equalsIgnoreCase(req.reportMode()) ? "GENERAL" : "TECHNICAL");

        // block submission if required fields are missing
        List<MissingInfoService.Field> missing = missingInfoService.missingRequired(bug);
        if (!missing.isEmpty()) {
            throw new MissingInfoException(new MissingInfoResponse(
                    missing.stream().map(f -> new FieldDto(f.key(), f.label())).toList(),
                    missingInfoService.missingRecommended(bug).stream()
                            .map(f -> new FieldDto(f.key(), f.label())).toList()));
        }

        // gibberish/placeholder reports are rejected outright and count as a strike; 3 of them
        // blocks the account (and emails admins). A decent report clears the counter. The strike
        // is committed in its own transaction (GibberishGuard) so rejecting this report doesn't
        // roll the strike back too.
        if (gibberishBlock) {
            String prose = trim(bug.getTitle()) + " " + trim(bug.getDescription()) + " " + trim(bug.getSteps());
            if (GibberishDetector.looksGibberish(prose, 0.4)) {
                GibberishGuard.Result res = gibberishGuard.strike(me.getId());
                if (res.blocked()) {
                    throw ApiException.forbidden("Your account has been blocked after repeated invalid or "
                            + "gibberish reports. Please contact an administrator.");
                }
                throw ApiException.badRequest("This report looks like gibberish or placeholder text. "
                        + "Please describe the actual problem — what happened, what you expected, and how to "
                        + "reproduce it. (Warning " + res.strikes() + " of 3 before your account is blocked.)");
            } else {
                gibberishGuard.clear(me.getId());
            }
        }

        // compute quality score and priority
        bug.setQuality(qualityService.score(bug));
        bug.setPriority(classifyPriority(bug));
        bug.setStatus(BugStatus.NEW);
        Instant t = Instant.now();
        bug.setCreatedAt(t);
        bug.setUpdatedAt(t);

        Bug saved = bugRepo.save(bug);
        saved.getActivities().add(new Activity(saved, me, "created", "Bug reported"));
        saved = bugRepo.save(saved);
        indexEmbedding(saved);   // optional pgvector index (no-op unless enabled)
        // no auto-assignment - a new bug waits in the triage queue until a project manager or
        // admin assigns it. The triage panel still SUGGESTS developers to help them choose.
        return BugDto.from(saved);
    }

    // uses the trained ML classifier if configured, otherwise falls back to the rule set
    private Priority classifyPriority(Bug bug) {
        if ("ml".equalsIgnoreCase(priorityModel) && priorityClassifier.isTrained()) {
            String text = trim(bug.getTitle()) + " " + trim(bug.getDescription());
            return priorityClassifier.predict(text).label();
        }
        return priorityService.classify(bug).level();
    }

    // ---------- reads ----------
    // Essential 8: the bug list (scoped to what the caller can actually see)
    public List<BugDto> list() {
        // Issue 07 — ADMIN sees all; every other role only bugs in their projects.
        return membershipQuery.accessibleBugs(currentUser()).stream().map(BugDto::from).toList();
    }

    // Essential 8: open one bug by id
    public BugDto get(String id) {
        // Issue 07 — non-admins may only open a bug whose project they can access.
        return BugDto.from(requireAccessibleBug(id));
    }

    // Essential 12: live duplicate check for an unsaved report (the form calls this as you type)
    public List<DuplicateMatchDto> checkDuplicates(CreateBugRequest req) {
        Bug candidate = new Bug();
        candidate.setTitle(trim(req.title()));
        candidate.setDescription(trim(req.description()));
        candidate.setCategory(trim(req.category()));
        if (req.projectId() != null && !req.projectId().isBlank()) {
            candidate.setProject(projectService.require(req.projectId()));
        }
        return duplicateService.findDuplicates(candidate).stream()
                .map(m -> new DuplicateMatchDto(BugSummaryDto.from(m.bug()),
                        (int) Math.round(m.similarity() * 100)))
                .toList();
    }

    // Essential 7: live quality breakdown for an unsaved report (drives the checklist on the form)
    public QualityDto previewQuality(CreateBugRequest req) {
        Bug candidate = new Bug();
        candidate.setTitle(trim(req.title()));
        candidate.setDescription(trim(req.description()));
        candidate.setSteps(trim(req.steps()));
        candidate.setExpected(trim(req.expected()));
        candidate.setActual(trim(req.actual()));
        candidate.setBrowser(trim(req.browser()));
        candidate.setDevice(trim(req.device()));
        candidate.setCategory(trim(req.category()));
        candidate.setSeverity(parseEnum(Severity.class, req.severity()));
        candidate.setLogs(trim(req.logs()));
        // Carry the selected "Who is reporting?" mode so the live checklist matches
        // the rule set (GENERAL vs TECHNICAL) that will actually score the report.
        candidate.setReportMode("GENERAL".equalsIgnoreCase(req.reportMode()) ? "GENERAL" : "TECHNICAL");
        // a screenshot the reporter has already picked (not uploaded yet) still lights up the
        // evidence rule in the live preview
        candidate.setPendingEvidence(req.hasEvidence());
        var r = qualityService.evaluate(candidate);
        return toQualityDto(r);
    }

    // ---------- triage panel ----------
    // Essential 12 + Desirable 4: bundles priority, de-inflation, dev suggestions and
    // duplicate/contrast analysis (all with their reasons) for the triage screen
    public TriageDto triage(String id) {
        Bug bug = requireAccessibleBug(id);
        var pr = priorityService.classify(bug);
        var priority = new PriorityDto(pr.level().name(), pr.points(), pr.reasons());

        var di = priorityService.deinflation(bug);
        var deinflation = new DeinflationDto(di.reporterSeverity(),
                di.reporterImplied().name(), di.groundedPriority().name(), di.inflated(), di.note());

        // Issue 03 — developer-assignment data is admin-only. Non-admins (e.g. developers)
        // get an empty suggestions list and no routing detail; priority/duplicates/contrast remain.
        boolean isAdmin = ServiceSupport.isManager(currentUser().getRole());
        var routing = suggestionService.route(bug);
        var suggestions = isAdmin
                ? routing.suggestions().stream()
                        .map(s -> new DeveloperSuggestionDto(
                                dev.bugassist.dto.UserDto.from(s.developer()),
                                s.score(), s.openLoad(), s.reasons(), s.skillMatch(), s.confidence()))
                        .toList()
                : List.<DeveloperSuggestionDto>of();
        var routingDto = isAdmin
                ? new RoutingDto(routing.routeToTriage(), routing.reason())
                : new RoutingDto(false, null);

        var matches = duplicateService.findDuplicates(bug);
        var duplicates = matches.stream()
                .map(m -> new DuplicateMatchDto(BugSummaryDto.from(m.bug()),
                        (int) Math.round(m.similarity() * 100)))
                .toList();

        // Contrastive analysis for each duplicate candidate.
        var contrasts = matches.stream()
                .map(m -> toContrastiveDto(bug, m.bug()))
                .toList();

        return new TriageDto(priority, deinflation, suggestions, routingDto, duplicates, contrasts);
    }

    // Essential 12 + Desirable 4: compares this bug against another one field by field
    public ContrastiveDto contrast(String id, String otherId) {
        Bug bug = requireAccessibleBug(id);
        Bug other = requireAccessibleBug(otherId);
        return toContrastiveDto(bug, other);
    }

    private ContrastiveDto toContrastiveDto(Bug bug, Bug other) {
        var r = contrastiveService.contrast(bug, other);
        var fields = r.fields().stream()
                .map(f -> new FieldDiffDto(f.label(), f.valueThis(), f.valueOther(), f.same()))
                .toList();
        return new ContrastiveDto(BugSummaryDto.from(other), r.similarity(),
                r.whySame(), r.whyDifferent(), fields,
                r.recommendation().name(), r.recommendationReason(), r.confidence());
    }

    // ---------- adaptive interview ----------
    // Extra (beyond the brief): pulls the follow-up questions for a bug (reporter can only run it on their own)
    public InterviewDto interview(String id) {
        Bug bug = requireAccessibleBug(id);
        User me = currentUser();
        if (me.getRole() == Role.REPORTER && !bug.getReporter().getId().equals(me.getId())) {
            throw ApiException.forbidden("You can only run the interview on your own report.");
        }
        var qs = interviewService.interview(bug);
        String category = qs.isEmpty() ? "General" : qs.get(0).category();

        // tries to reword questions via Ollama, falls back to the plain wording if AI's off
        List<String> phrased = aiTextService.naturaliseQuestions(category,
                qs.stream().map(InterviewService.Question::question).toList());

        List<InterviewQuestionDto> dtos = new java.util.ArrayList<>();
        for (int i = 0; i < qs.size(); i++) {
            var q = qs.get(i);
            dtos.add(new InterviewQuestionDto(q.topic(), phrased.get(i), q.importance(), q.category()));
        }
        return new InterviewDto(category, dtos);
    }

    // Extra: saves the interview answers, appends them to the report and re-scores it
    @Transactional
    public InterviewResultDto submitInterview(String id, List<InterviewAnswerDto> answers) {
        Bug bug = requireAccessibleBug(id);
        User me = currentUser();
        if (me.getRole() == Role.REPORTER && !bug.getReporter().getId().equals(me.getId())) {
            throw ApiException.forbidden("You can only answer the interview on your own report.");
        }
        int before = bug.getQuality();

        var mapped = (answers == null ? List.<InterviewAnswerDto>of() : answers).stream()
                .filter(a -> a != null && a.answer() != null && !a.answer().isBlank())
                .map(a -> new InterviewService.Answer(a.topic(), a.question(), a.answer()))
                .toList();

        if (!mapped.isEmpty()) {
            String addendum = interviewService.formatAnswers(mapped);
            bug.setDescription((bug.getDescription() == null ? "" : bug.getDescription()) + addendum);
            bug.setQuality(qualityService.score(bug));
            bug.setPriority(priorityService.classify(bug).level());
            bug.setUpdatedAt(Instant.now());
            bug.getActivities().add(new Activity(bug, me, "interview",
                    "Added " + mapped.size() + " follow-up answer(s) via adaptive interview"));
            bug = bugRepo.save(bug);
        }
        return new InterviewResultDto(before, bug.getQuality(), BugDto.from(bug));
    }

    // ---------- contrastive actions ----------
    // Essential 11 (sibling of duplicate-linking): link two reports as "related", not the same bug
    @Transactional
    public BugDto markRelated(String id, String otherId) {
        requireDeveloperOrAdmin();
        if (id.equals(otherId)) throw ApiException.badRequest("A bug cannot be related to itself.");
        Bug bug = requireAccessibleBug(id);
        Bug other = requireAccessibleBug(otherId);
        bug.getRelatedIds().add(other.getId());
        other.getRelatedIds().add(bug.getId());
        bug.setUpdatedAt(Instant.now());
        other.setUpdatedAt(Instant.now());
        bug.getActivities().add(new Activity(bug, currentUser(), "related",
                "Linked as related to \"" + other.getTitle() + "\""));
        bugRepo.save(other);
        return BugDto.from(bugRepo.save(bug));
    }

    // Essential 10: posts a "need more info" comment back to the reporter
    @Transactional
    public BugDto requestInfo(String id, String message) {
        requireDeveloperOrAdmin();
        Bug bug = requireAccessibleBug(id);
        User me = currentUser();
        String text = (message == null || message.isBlank())
                ? "More information is needed to triage this report. Could you add reproduction steps, "
                  + "the exact error message, and what you expected to happen?"
                : message.trim();
        bug.getComments().add(new Comment(bug, me, text));
        bug.getActivities().add(new Activity(bug, me, "request-info", "Requested more information from the reporter"));
        bug.setUpdatedAt(Instant.now());
        return BugDto.from(bugRepo.save(bug));
    }

    // Essential 7: quality breakdown for a saved bug
    public QualityDto quality(String id) {
        return toQualityDto(qualityService.evaluate(requireAccessibleBug(id)));
    }

    // ---------- actions (developer / admin) ----------
    // Essential 9: status update workflow (logs it + emails the reporter)
    @Transactional
    public BugDto updateStatus(String id, String statusStr) {
        requireDeveloperOrAdmin();
        Bug bug = requireAccessibleBug(id);
        BugStatus status = parseEnum(BugStatus.class, statusStr);
        bug.setStatus(status);
        bug.setUpdatedAt(Instant.now());
        bug.getActivities().add(new Activity(bug, currentUser(), "status",
                "Status -> " + pretty(status.name())));
        BugDto dto = BugDto.from(bugRepo.save(bug));
        notify(bug.getReporter(), "Your bug \"" + bug.getTitle() + "\" changed status",
                "The status of your report is now: " + pretty(status.name()) + ".");
        return dto;
    }

    // Essential 12 (acting on the suggestion): assign a dev - only one who's on this project
    @Transactional
    public BugDto assign(String id, String developerId) {
        requireManager();
        Bug bug = requireAccessibleBug(id);
        if (developerId == null || developerId.isBlank()) {
            bug.setAssignee(null);
            bug.getActivities().add(new Activity(bug, currentUser(), "assign", "Unassigned"));
        } else {
            User dev = userRepo.findById(developerId)
                    .orElseThrow(() -> ApiException.notFound("Developer not found"));
            if (dev.getRole() != Role.DEVELOPER) {
                throw ApiException.badRequest("User is not a developer.");
            }
            // a developer can only be handed a bug in a project they actually belong to,
            // otherwise they'd be assigned work they can't even open
            if (!membershipQuery.canAccessProject(dev, bug.getProject().getId())) {
                throw ApiException.badRequest(dev.getName() + " is not a member of this bug's project.");
            }
            bug.setAssignee(dev);
            if (bug.getStatus() == BugStatus.NEW) bug.setStatus(BugStatus.TRIAGED);
            bug.getActivities().add(new Activity(bug, currentUser(), "assign",
                    "Assigned to " + dev.getName()));
            notify(dev, "You were assigned bug \"" + bug.getTitle() + "\"",
                    "You have been assigned a " + bug.getPriority().name().toLowerCase()
                    + "-priority bug in " + bug.getProject().getProjectKey() + ".");
            // in-app bell too, so the developer sees it even when email is off (demo mode)
            notificationService.notify(dev,
                    "You were assigned \"" + bug.getTitle() + "\" in " + bug.getProject().getProjectKey(), "/bugs");
        }
        bug.setUpdatedAt(Instant.now());
        return BugDto.from(bugRepo.save(bug));
    }

    // Essential 10: add a comment (and ping the reporter if it wasn't them)
    @Transactional
    public BugDto addComment(String id, String text) {
        requireDeveloperOrAdmin();
        Bug bug = requireAccessibleBug(id);
        User me = currentUser();
        bug.getComments().add(new Comment(bug, me, text.trim()));
        bug.getActivities().add(new Activity(bug, me, "comment", "Added a comment"));
        bug.setUpdatedAt(Instant.now());
        BugDto dto = BugDto.from(bugRepo.save(bug));
        // Notify the reporter of developer/admin comments on their report.
        if (!me.getId().equals(bug.getReporter().getId())) {
            notify(bug.getReporter(), "New comment on your bug \"" + bug.getTitle() + "\"",
                    me.getName() + " commented: " + text.trim());
        }
        return dto;
    }

    // ---------- external tracker link (GitHub / GitLab) ----------
    // Optional (stretch): GitHub/GitLab external tracker link
    @Transactional
    public BugDto setExternalLink(String id, String url) {
        requireDeveloperOrAdmin();
        Bug bug = requireAccessibleBug(id);
        String u = url == null ? null : url.trim();
        if (u != null && !u.isEmpty() && !(u.startsWith("http://") || u.startsWith("https://"))) {
            throw ApiException.badRequest("Link must be an http(s) URL.");
        }
        bug.setExternalUrl(u == null || u.isEmpty() ? null : u);
        bug.setUpdatedAt(Instant.now());
        bug.getActivities().add(new Activity(bug, currentUser(), "link",
                bug.getExternalUrl() == null ? "Removed external issue link" : "Linked an external tracker issue"));
        return BugDto.from(bugRepo.save(bug));
    }

    // ---------- CSV export ----------
    // Optional (stretch): CSV export (same project scoping as list so it can't leak other projects)
    public String exportCsv() {
        // Same project scoping as list() so an export can never leak other projects' bugs.
        List<Bug> bugs = membershipQuery.accessibleBugs(currentUser());
        StringBuilder sb = new StringBuilder();
        sb.append("Reference,Title,Project,Category,Severity,Priority,Status,Quality,Reporter,Assignee,Created\n");
        for (Bug b : bugs) {
            String ref = b.getProject().getProjectKey() + "-"
                    + b.getId().substring(Math.max(0, b.getId().length() - 4));
            sb.append(String.join(",",
                    csv(ref), csv(b.getTitle()), csv(b.getProject().getProjectKey()),
                    csv(b.getCategory()), csv(b.getSeverity() == null ? "" : b.getSeverity().name()),
                    csv(b.getPriority().name()), csv(b.getStatus().name()), csv(String.valueOf(b.getQuality())),
                    csv(b.getReporter().getName()), csv(b.getAssignee() == null ? "" : b.getAssignee().getName()),
                    csv(b.getCreatedAt().toString()))).append('\n');
        }
        return sb.toString();
    }

    private static String csv(String v) {
        if (v == null) return "";
        String s = v;
        // stop Excel/Sheets treating a title like "=HYPERLINK(...)" as a live formula -
        // prefix a leading =,+,-,@ (or tab/CR) with an apostrophe so it stays plain text
        if (!s.isEmpty() && "=+-@\t\r".indexOf(s.charAt(0)) >= 0) {
            s = "'" + s;
        }
        s = s.replace("\"", "\"\"");
        return (s.contains(",") || s.contains("\"") || s.contains("\n")) ? "\"" + s + "\"" : s;
    }

    // Essential 11: admin marks this report as a duplicate of an original and links them
    @Transactional
    public BugDto markDuplicate(String id, String originalId) {
        requireAdmin();
        Bug bug = requireAccessibleBug(id);
        Bug original = requireAccessibleBug(originalId);
        bug.setStatus(BugStatus.DUPLICATE);
        bug.setDuplicateOf(original.getId());
        bug.setUpdatedAt(Instant.now());
        bug.getActivities().add(new Activity(bug, currentUser(), "duplicate",
                "Marked as duplicate of \"" + original.getTitle() + "\""));
        return BugDto.from(bugRepo.save(bug));
    }

    // ---------- summarisation (LLM, with rule-based fallback) ----------
    // Extra (beyond the brief): one-paragraph summary of the report + discussion for whoever picks it up
    public SummaryDto summarise(String id) {
        Bug bug = requireAccessibleBug(id);
        User me = currentUser();
        if (me.getRole() == Role.REPORTER && !bug.getReporter().getId().equals(me.getId())) {
            throw ApiException.forbidden("You can only summarise bugs you reported.");
        }
        StringBuilder content = new StringBuilder();
        content.append("Title: ").append(nz(bug.getTitle())).append('\n');
        content.append("Category: ").append(nz(bug.getCategory()))
               .append(", Severity: ").append(bug.getSeverity() == null ? "-" : bug.getSeverity().name())
               .append(", Priority: ").append(bug.getPriority().name()).append('\n');
        content.append("Description: ").append(nz(bug.getDescription())).append('\n');
        if (bug.getSteps() != null) content.append("Steps: ").append(bug.getSteps()).append('\n');
        if (bug.getExpected() != null) content.append("Expected: ").append(bug.getExpected()).append('\n');
        if (bug.getActual() != null) content.append("Actual: ").append(bug.getActual()).append('\n');
        if (bug.getLogs() != null) content.append("Logs: ").append(bug.getLogs()).append('\n');
        if (!bug.getComments().isEmpty()) {
            content.append("Discussion:\n");
            bug.getComments().forEach(c -> content.append("- ").append(c.getText()).append('\n'));
        }

        String fallback = extractiveSummary(bug);
        String summary = aiTextService.summarise(content.toString(), fallback);
        return new SummaryDto(summary, aiTextService.isEnabled());
    }

    // builds a summary straight from the fields, used when AI is off
    private String extractiveSummary(Bug bug) {
        StringBuilder s = new StringBuilder();
        String cat = bug.getCategory() == null ? "General" : bug.getCategory();
        s.append(cat).append(" issue in ").append(bug.getProject().getProjectKey())
         .append(": ").append(nz(bug.getTitle())).append(". ");
        if (bug.getExpected() != null && bug.getActual() != null) {
            s.append("Expected ").append(trimTo(bug.getExpected(), 120))
             .append("; actual ").append(trimTo(bug.getActual(), 120)).append(". ");
        }
        s.append("Priority ").append(pretty(bug.getPriority().name()))
         .append(", quality ").append(bug.getQuality()).append("/100");
        int c = bug.getComments().size();
        s.append(c > 0 ? ", with " + c + " comment(s)." : ".");
        return s.toString();
    }

    private static String nz(String v) { return v == null || v.isBlank() ? "—" : v; }
    private static String trimTo(String v, int max) {
        v = v.trim().replaceAll("\\s+", " ");
        return v.length() <= max ? v : v.substring(0, max) + "…";
    }

    // ---------- file evidence ----------
    public record AttachmentContent(byte[] data, String contentType, String filename) { }

    // Essential 5: attach screenshot/file evidence (re-scores quality since evidence counts)
    @Transactional
    public BugDto addAttachment(String id, MultipartFile file) {
        Bug bug = requireAccessibleBug(id);
        User me = currentUser();
        // Reporter may only attach to their own bug; developers/admins to any.
        if (me.getRole() == Role.REPORTER && !bug.getReporter().getId().equals(me.getId())) {
            throw ApiException.forbidden("You can only add evidence to bugs you reported.");
        }
        var stored = storageService.store(file);
        bug.getAttachments().add(new Attachment(bug, stored.filename(),
                stored.storagePath(), stored.contentType(), stored.size()));
        // Evidence contributes to the quality score — recompute it.
        bug.setQuality(qualityService.score(bug));
        bug.setUpdatedAt(Instant.now());
        bug.getActivities().add(new Activity(bug, me, "attachment",
                "Added evidence: " + stored.filename()));
        return BugDto.from(bugRepo.save(bug));
    }

    // Essential 5: download/view a piece of evidence back
    public AttachmentContent readAttachment(String bugId, String attachmentId) {
        Bug bug = requireAccessibleBug(bugId);
        User me = currentUser();
        if (me.getRole() == Role.REPORTER && !bug.getReporter().getId().equals(me.getId())) {
            throw ApiException.forbidden("You can only view evidence on bugs you reported.");
        }
        Attachment att = bug.getAttachments().stream()
                .filter(a -> a.getId().equals(attachmentId))
                .findFirst()
                .orElseThrow(() -> ApiException.notFound("Attachment not found."));
        return new AttachmentContent(storageService.read(att.getStoragePath()),
                att.getContentType(), att.getFilename());
    }

    // ---------- helpers ----------
    public Bug require(String id) {
        return bugRepo.findById(id)
                .orElseThrow(() -> ApiException.notFound("Bug not found: " + id));
    }

    // fetch a bug AND make sure the caller is actually allowed into its project.
    // every by-id action goes through this so you can't poke at another project's bug
    // just by knowing/guessing its id.
    private Bug requireAccessibleBug(String id) {
        Bug bug = require(id);
        User me = currentUser();
        if (me.getRole() != Role.ADMIN && !membershipQuery.canAccessProject(me, bug.getProject().getId())) {
            throw ApiException.forbidden("You do not have access to this project's bugs.");
        }
        return bug;
    }

    private void requireDeveloperOrAdmin() {
        Role r = currentUser().getRole();
        if (r != Role.DEVELOPER && r != Role.ADMIN) {
            throw ApiException.forbidden("Requires developer or admin role.");
        }
    }
    private void requireAdmin() {
        if (currentUser().getRole() != Role.ADMIN) {
            throw ApiException.forbidden("Requires admin role.");
        }
    }
    private void requireManager() {
        if (!ServiceSupport.isManager(currentUser().getRole())) {
            throw ApiException.forbidden("Requires manager role.");
        }
    }

    private QualityDto toQualityDto(QualityScoreService.Result r) {
        List<QualityRuleDto> rules = new java.util.ArrayList<>();
        r.passed().forEach(rule -> rules.add(new QualityRuleDto(rule.key(), rule.label(), rule.points(), true)));
        r.missing().forEach(rule -> rules.add(new QualityRuleDto(rule.key(), rule.label(), rule.points(), false)));
        return new QualityDto(r.score(), r.grade(), r.earned(), r.max(), r.ruleset(), rules);
    }

    private static String trim(String s) { return s == null ? null : s.trim(); }
    private static String pretty(String enumName) {
        String[] parts = enumName.toLowerCase().split("_");
        StringBuilder sb = new StringBuilder();
        for (String p : parts) sb.append(Character.toUpperCase(p.charAt(0))).append(p.substring(1)).append(' ');
        return sb.toString().trim();
    }
}
