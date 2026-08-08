package dev.bugassist.service;

import dev.bugassist.domain.*;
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

/**
 * Core bug workflow: structured reporting with a missing-information gate,
 * explainable quality scoring and priority classification, role-scoped listing,
 * status updates, assignment and comments.
 */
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
    private final MailService mailService;
    private final StorageService storageService;
    private final PriorityClassifierService priorityClassifier;

    @Value("${bugassist.auto-assign.enabled:true}")
    private boolean autoAssignEnabled;

    /** Flag placeholder / keyboard-mashed reports and strike the account after repeated offences. */
    @Value("${bugassist.gibberish.block:true}")
    private boolean gibberishBlock;

    /** Priority engine used at submission: "rules" (default, explainable) or "ml" (trained Naive-Bayes). */
    @Value("${bugassist.priority.model:rules}")
    private String priorityModel;

    public BugService(BugRepository bugRepo, UserRepository userRepo, ProjectService projectService,
                      QualityScoreService qualityService, MissingInfoService missingInfoService,
                      PriorityClassificationService priorityService,
                      DuplicateDetectionService duplicateService,
                      DeveloperSuggestionService suggestionService,
                      InterviewService interviewService,
                      ContrastiveTriageService contrastiveService,
                      MailService mailService,
                      StorageService storageService,
                      PriorityClassifierService priorityClassifier) {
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
        this.mailService = mailService;
        this.storageService = storageService;
        this.priorityClassifier = priorityClassifier;
    }

    /**
     * Priority for a new/updated bug: the trained ML classifier when
     * bugassist.priority.model=ml (and it trained), otherwise the explainable rules.
     * The rule engine still powers the /priority and /triage "why" views regardless.
     */
    private Priority classifyPriority(Bug bug) {
        if ("ml".equalsIgnoreCase(priorityModel) && priorityClassifier.isTrained()) {
            String text = (trim(bug.getTitle()) == null ? "" : trim(bug.getTitle())) + " "
                    + (trim(bug.getDescription()) == null ? "" : trim(bug.getDescription()));
            return priorityClassifier.predict(text).label();
        }
        return priorityService.classify(bug).level();
    }

    private void notify(User to, String subject, String body) {
        if (to != null && to.getEmail() != null) mailService.send(to.getEmail(), subject, body);
    }

    // ---------- creation ----------
    @Transactional
    public BugDto create(CreateBugRequest req) {
        User me = currentUser();
        if (me.isBlocked()) {
            throw ApiException.forbidden("Your account has been blocked due to repeated invalid reports. Please contact an administrator.");
        }
        Project project = projectService.require(req.projectId());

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

        // Essential req #6 — block submission if required fields are missing.
        List<MissingInfoService.Field> missing = missingInfoService.missingRequired(bug);
        if (!missing.isEmpty()) {
            throw new MissingInfoException(new MissingInfoResponse(
                    missing.stream().map(f -> new FieldDto(f.key(), f.label())).toList(),
                    missingInfoService.missingRecommended(bug).stream()
                            .map(f -> new FieldDto(f.key(), f.label())).toList()));
        }

        // Placeholder / keyboard-mashed reports are allowed through, but repeated
        // offences strike the account; after 3 consecutive gibberish reports the
        // user is blocked and all admins are emailed. A good report resets the count.
        if (gibberishBlock) {
            String prose = trim(bug.getTitle()) + " " + trim(bug.getDescription()) + " " + trim(bug.getSteps());
            if (GibberishDetector.looksGibberish(prose, 0.4)) {
                me.setGibberishStrikes(me.getGibberishStrikes() + 1);
                if (me.getGibberishStrikes() >= 3) {
                    me.setBlocked(true);
                    for (User admin : userRepo.findByRole(Role.ADMIN)) {
                        notify(admin, "A user has been blocked for repeated invalid reports",
                                "The account " + me.getName() + " (" + me.getEmail() + ", id " + me.getId()
                                + ") has been automatically blocked after " + me.getGibberishStrikes()
                                + " unreadable / placeholder bug reports. Review and unblock if appropriate.");
                    }
                }
                userRepo.save(me);
            } else if (me.getGibberishStrikes() > 0) {
                me.setGibberishStrikes(0);
                userRepo.save(me);
            }
        }

        // Essential req #7 & #12 — compute quality and priority via rule engines.
        bug.setQuality(qualityService.score(bug));
        bug.setPriority(classifyPriority(bug));
        bug.setStatus(BugStatus.NEW);
        Instant t = Instant.now();
        bug.setCreatedAt(t);
        bug.setUpdatedAt(t);

        Bug saved = bugRepo.save(bug);
        saved.getActivities().add(new Activity(saved, me, "created", "Bug reported"));
        saved = bugRepo.save(saved);
        saved = autoAllocate(saved, me);   // automatic developer allocation for high-priority bugs
        return BugDto.from(saved);
    }

    /**
     * Automatic developer allocation (brief requirement). Assigns the top
     * suggestion when the anti-bounce routing is confident, but only for serious
     * ("major threat") bugs; lower-priority ones wait for manual triage rather
     * than risk a costly mis-assignment.
     */
    private Bug autoAllocate(Bug bug, User actor) {
        if (!autoAssignEnabled || bug.getAssignee() != null) return bug;
        if (bug.getPriority() != Priority.HIGH && bug.getPriority() != Priority.CRITICAL) return bug;
        var routing = suggestionService.route(bug);
        if (routing.routeToTriage() || routing.suggestions().isEmpty()) return bug;
        var top = routing.suggestions().get(0);
        bug.setAssignee(top.developer());
        bug.setStatus(BugStatus.TRIAGED);
        bug.getActivities().add(new Activity(bug, actor, "assign",
                "Auto-assigned to " + top.developer().getName() + " (" + top.confidence() + "% confidence)"));
        bug.setUpdatedAt(Instant.now());
        Bug saved = bugRepo.save(bug);
        notify(top.developer(), "You were auto-assigned bug \"" + bug.getTitle() + "\"",
                "BugAssist automatically allocated a " + bug.getPriority().name().toLowerCase()
                + "-priority bug in " + bug.getProject().getProjectKey() + " to you.");
        return saved;
    }

    // ---------- reads ----------
    public List<BugDto> list() {
        User me = currentUser();
        List<Bug> bugs = switch (me.getRole()) {
            case REPORTER -> bugRepo.findByReporterOrderByCreatedAtDesc(me);
            default -> bugRepo.findAllByOrderByCreatedAtDesc();  // developer & admin see all
        };
        return bugs.stream().map(BugDto::from).toList();
    }

    public BugDto get(String id) {
        Bug bug = require(id);
        User me = currentUser();
        // Reporters may only view their own bugs (essential req #8).
        if (me.getRole() == Role.REPORTER && !bug.getReporter().getId().equals(me.getId())) {
            throw ApiException.forbidden("You can only view bugs you reported.");
        }
        return BugDto.from(bug);
    }

    /** Live quality breakdown for an unsaved candidate (used by the report form). */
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
        return toQualityDto(qualityService.evaluate(candidate));
    }

    public QualityDto quality(String id) {
        return toQualityDto(qualityService.evaluate(require(id)));
    }

    /** Explainable priority for a saved bug (essential req #12). */
    public PriorityDto priority(String id) {
        var pr = priorityService.classify(require(id));
        return new PriorityDto(pr.level().name(), pr.points(), pr.reasons());
    }

    /** Live duplicate check for an unsaved candidate (used by the report form). */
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

    // ---------- triage panel ----------
    public TriageDto triage(String id) {
        requireDeveloperOrAdmin();
        Bug bug = require(id);
        var pr = priorityService.classify(bug);
        var priority = new PriorityDto(pr.level().name(), pr.points(), pr.reasons());

        var di = priorityService.deinflation(bug);
        var deinflation = new DeinflationDto(di.reporterSeverity(),
                di.reporterImplied().name(), di.groundedPriority().name(), di.inflated(), di.note());

        var routing = suggestionService.route(bug);
        var suggestions = routing.suggestions().stream()
                .map(s -> new DeveloperSuggestionDto(
                        dev.bugassist.dto.UserDto.from(s.developer()),
                        s.score(), s.openLoad(), s.reasons(), s.skillMatch(), s.confidence()))
                .toList();
        var routingDto = new RoutingDto(routing.routeToTriage(), routing.reason());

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

    /** Contrastive analysis of one bug against another (headline feature). */
    public ContrastiveDto contrast(String id, String otherId) {
        requireDeveloperOrAdmin();
        Bug bug = require(id);
        Bug other = require(otherId);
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
    public InterviewDto interview(String id) {
        Bug bug = require(id);
        User me = currentUser();
        if (me.getRole() == Role.REPORTER && !bug.getReporter().getId().equals(me.getId())) {
            throw ApiException.forbidden("You can only run the interview on your own report.");
        }
        var qs = interviewService.interview(bug);
        String category = qs.isEmpty() ? "General" : qs.get(0).category();
        List<InterviewQuestionDto> dtos = qs.stream()
                .map(q -> new InterviewQuestionDto(q.topic(), q.question(), q.importance(), q.category()))
                .toList();
        return new InterviewDto(category, dtos);
    }

    @Transactional
    public InterviewResultDto submitInterview(String id, List<InterviewAnswerDto> answers) {
        Bug bug = require(id);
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
            bug.setPriority(classifyPriority(bug));
            bug.setUpdatedAt(Instant.now());
            bug.getActivities().add(new Activity(bug, me, "interview",
                    "Added " + mapped.size() + " follow-up answer(s) via adaptive interview"));
            bug = bugRepo.save(bug);
        }
        return new InterviewResultDto(before, bug.getQuality(), BugDto.from(bug));
    }

    // ---------- contrastive triage actions ----------
    @Transactional
    public BugDto markDuplicate(String id, String originalId) {
        requireAdmin();
        Bug bug = require(id);
        Bug original = require(originalId);
        bug.setStatus(BugStatus.DUPLICATE);
        bug.setDuplicateOf(original.getId());
        bug.setUpdatedAt(Instant.now());
        bug.getActivities().add(new Activity(bug, currentUser(), "duplicate",
                "Marked as duplicate of \"" + original.getTitle() + "\""));
        return BugDto.from(bugRepo.save(bug));
    }

    @Transactional
    public BugDto markRelated(String id, String otherId) {
        requireDeveloperOrAdmin();
        if (id.equals(otherId)) throw ApiException.badRequest("A bug cannot be related to itself.");
        Bug bug = require(id);
        Bug other = require(otherId);
        bug.getRelatedIds().add(other.getId());
        other.getRelatedIds().add(bug.getId());
        bug.setUpdatedAt(Instant.now());
        other.setUpdatedAt(Instant.now());
        bug.getActivities().add(new Activity(bug, currentUser(), "related",
                "Linked as related to \"" + other.getTitle() + "\""));
        bugRepo.save(other);
        return BugDto.from(bugRepo.save(bug));
    }

    @Transactional
    public BugDto requestInfo(String id, String message) {
        requireDeveloperOrAdmin();
        Bug bug = require(id);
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

    // ---------- actions (developer / admin) ----------
    @Transactional
    public BugDto updateStatus(String id, String statusStr) {
        requireDeveloperOrAdmin();
        Bug bug = require(id);
        BugStatus status = parseEnum(BugStatus.class, statusStr);
        bug.setStatus(status);
        bug.setUpdatedAt(Instant.now());
        bug.getActivities().add(new Activity(bug, currentUser(), "status",
                "Status -> " + pretty(status.name())));
        return BugDto.from(bugRepo.save(bug));
    }

    @Transactional
    public BugDto assign(String id, String developerId) {
        requireAdmin();
        Bug bug = require(id);
        if (developerId == null || developerId.isBlank()) {
            bug.setAssignee(null);
            bug.getActivities().add(new Activity(bug, currentUser(), "assign", "Unassigned"));
        } else {
            User dev = userRepo.findById(developerId)
                    .orElseThrow(() -> ApiException.notFound("Developer not found"));
            if (dev.getRole() != Role.DEVELOPER) {
                throw ApiException.badRequest("User is not a developer.");
            }
            bug.setAssignee(dev);
            if (bug.getStatus() == BugStatus.NEW) bug.setStatus(BugStatus.TRIAGED);
            bug.getActivities().add(new Activity(bug, currentUser(), "assign",
                    "Assigned to " + dev.getName()));
        }
        bug.setUpdatedAt(Instant.now());
        return BugDto.from(bugRepo.save(bug));
    }

    @Transactional
    public BugDto addComment(String id, String text) {
        requireDeveloperOrAdmin();
        Bug bug = require(id);
        User me = currentUser();
        bug.getComments().add(new Comment(bug, me, text.trim()));
        bug.getActivities().add(new Activity(bug, me, "comment", "Added a comment"));
        bug.setUpdatedAt(Instant.now());
        return BugDto.from(bugRepo.save(bug));
    }

    // ---------- file evidence (screenshots / attachments) ----------
    public record AttachmentContent(byte[] data, String contentType, String filename) { }

    @Transactional
    public BugDto addAttachment(String id, MultipartFile file) {
        Bug bug = require(id);
        User me = currentUser();
        // Reporters may only attach to their own bugs; developers/admins to any.
        if (me.getRole() == Role.REPORTER && !bug.getReporter().getId().equals(me.getId())) {
            throw ApiException.forbidden("You can only attach files to bugs you reported.");
        }
        var stored = storageService.store(file);
        bug.getAttachments().add(new Attachment(bug, stored.filename(), stored.storagePath(),
                stored.contentType(), stored.size()));
        bug.getActivities().add(new Activity(bug, me, "attachment", "Added evidence: " + stored.filename()));
        bug.setUpdatedAt(Instant.now());
        return BugDto.from(bugRepo.save(bug));
    }

    public AttachmentContent readAttachment(String bugId, String attachmentId) {
        Bug bug = require(bugId);
        User me = currentUser();
        if (me.getRole() == Role.REPORTER && !bug.getReporter().getId().equals(me.getId())) {
            throw ApiException.forbidden("You can only view attachments on bugs you reported.");
        }
        Attachment att = bug.getAttachments().stream()
                .filter(a -> a.getId().equals(attachmentId)).findFirst()
                .orElseThrow(() -> ApiException.notFound("Attachment not found."));
        return new AttachmentContent(storageService.read(att.getStoragePath()),
                att.getContentType(), att.getFilename());
    }

    // ---------- helpers ----------
    public Bug require(String id) {
        return bugRepo.findById(id)
                .orElseThrow(() -> ApiException.notFound("Bug not found: " + id));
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

    private QualityDto toQualityDto(QualityScoreService.Result r) {
        List<QualityRuleDto> rules = new java.util.ArrayList<>();
        r.passed().forEach(rule -> rules.add(new QualityRuleDto(rule.key(), rule.label(), rule.points(), true)));
        r.missing().forEach(rule -> rules.add(new QualityRuleDto(rule.key(), rule.label(), rule.points(), false)));
        return new QualityDto(r.score(), r.grade(), r.earned(), r.max(), rules);
    }

    private static String trim(String s) { return s == null ? null : s.trim(); }
    private static String pretty(String enumName) {
        String[] parts = enumName.toLowerCase().split("_");
        StringBuilder sb = new StringBuilder();
        for (String p : parts) sb.append(Character.toUpperCase(p.charAt(0))).append(p.substring(1)).append(' ');
        return sb.toString().trim();
    }
}
