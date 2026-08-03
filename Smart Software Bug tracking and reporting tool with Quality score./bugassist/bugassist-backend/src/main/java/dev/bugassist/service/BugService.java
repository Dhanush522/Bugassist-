package dev.bugassist.service;

import dev.bugassist.domain.*;
import dev.bugassist.dto.BugDtos.*;
import dev.bugassist.exception.ApiException;
import dev.bugassist.exception.MissingInfoException;
import dev.bugassist.repository.*;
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
    private final StorageService storageService;

    public BugService(BugRepository bugRepo, UserRepository userRepo, ProjectService projectService,
                      QualityScoreService qualityService, MissingInfoService missingInfoService,
                      PriorityClassificationService priorityService, StorageService storageService) {
        this.bugRepo = bugRepo;
        this.userRepo = userRepo;
        this.projectService = projectService;
        this.qualityService = qualityService;
        this.missingInfoService = missingInfoService;
        this.priorityService = priorityService;
        this.storageService = storageService;
    }

    // ---------- creation ----------
    @Transactional
    public BugDto create(CreateBugRequest req) {
        User me = currentUser();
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

        // Essential req #7 & #12 — compute quality and priority via rule engines.
        bug.setQuality(qualityService.score(bug));
        bug.setPriority(priorityService.classify(bug).level());
        bug.setStatus(BugStatus.NEW);
        Instant t = Instant.now();
        bug.setCreatedAt(t);
        bug.setUpdatedAt(t);

        Bug saved = bugRepo.save(bug);
        saved.getActivities().add(new Activity(saved, me, "created", "Bug reported"));
        return BugDto.from(bugRepo.save(saved));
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
