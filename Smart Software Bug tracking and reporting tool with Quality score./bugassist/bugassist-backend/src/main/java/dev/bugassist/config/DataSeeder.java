package dev.bugassist.config;

import dev.bugassist.domain.*;
import dev.bugassist.repository.*;
import dev.bugassist.service.PriorityClassificationService;
import dev.bugassist.service.QualityScoreService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Set;

// Extra (beyond the brief): demo data seeding (h2/dev) - fills the app with sample
// users/projects/bugs on first run so it isn't empty when I open it.
// handy for the demo - gives me one of each role (admin/dev/reporter) ready to log in with.
// Runs on whatever DB is configured (Postgres or H2), but ONLY when bugassist.seed.enabled
// is true AND the users table is empty. For a real production deploy set
// bugassist.seed.enabled=false so it never creates the known demo admin.
@Component
public class DataSeeder implements CommandLineRunner {

    private final UserRepository userRepo;
    private final ProjectRepository projectRepo;
    private final BugRepository bugRepo;
    private final ProjectMembershipRepository membershipRepo;
    private final PasswordEncoder encoder;
    private final QualityScoreService qualityService;
    private final PriorityClassificationService priorityService;

    @Value("${bugassist.seed.enabled:true}")
    private boolean seedEnabled;

    public DataSeeder(UserRepository userRepo, ProjectRepository projectRepo, BugRepository bugRepo,
                      ProjectMembershipRepository membershipRepo,
                      PasswordEncoder encoder, QualityScoreService qualityService,
                      PriorityClassificationService priorityService) {
        this.userRepo = userRepo;
        this.projectRepo = projectRepo;
        this.bugRepo = bugRepo;
        this.membershipRepo = membershipRepo;
        this.encoder = encoder;
        this.qualityService = qualityService;
        this.priorityService = priorityService;
    }

    private Instant daysAgo(int n) { return Instant.now().minus(n, ChronoUnit.DAYS); }

    @Override
    public void run(String... args) {
        if (!seedEnabled || userRepo.count() > 0) return;

        // ----- users -----
        User admin = user("Ava Reyes", "admin@bugassist.dev", "admin123", Role.ADMIN, Set.of(), "#f2668b");
        User kai   = user("Kai Nakamura", "kai@bugassist.dev", "dev123", Role.DEVELOPER,
                Set.of("API/Backend", "Database", "Performance", "Authentication"), "#35c9b0");
        User lena  = user("Lena Ortiz", "lena@bugassist.dev", "dev123", Role.DEVELOPER,
                Set.of("UI/Frontend", "Mobile"), "#8b7cf6");
        User sam   = user("Sam Okoye", "sam@bugassist.dev", "dev123", Role.DEVELOPER,
                Set.of("Security", "Payments", "Authentication"), "#5b9bf7");
        User priya = user("Priya Menon", "priya@bugassist.dev", "rep123", Role.REPORTER, Set.of(), "#f2b134");
        User tom   = user("Tom Fischer", "tom@bugassist.dev", "rep123", Role.REPORTER, Set.of(), "#3ddc97");
        userRepo.saveAll(List.of(admin, kai, lena, sam, priya, tom));

        // ----- projects -----
        Project shop   = new Project("SHOP", "ShopFlow E-Commerce", "Customer storefront and checkout platform.");
        Project portal = new Project("PORT", "Admin Portal", "Internal operations and management dashboard.");
        Project mob    = new Project("MOB", "Mobile Companion App", "iOS/Android companion for ShopFlow.");
        projectRepo.saveAll(List.of(shop, portal, mob));

        // ----- bugs -----
        save(bug(shop, priya, sam, "Checkout fails with 500 error on card payment",
                "When paying with a Visa card the checkout page returns a 500 server error and the order is not created. Customers are charged but see an error screen. This is causing lost orders on production.",
                "1. Add any item to cart\n2. Go to checkout\n3. Enter Visa card details\n4. Click Pay Now\n5. Observe 500 error",
                "Payment processes and an order confirmation is shown.",
                "Page shows 'Internal Server Error 500' and no order is created, but the card is charged.",
                "Chrome", "Desktop", "Payments", Severity.BLOCKER, Frequency.ALWAYS,
                "NullPointerException at PaymentService.capture line 88", BugStatus.IN_PROGRESS, daysAgo(4)));

        save(bug(shop, tom, null, "Card payment returns error 500 at checkout",
                "Paying by credit card gives a server error at the final step and the order does not go through. Happens for most card payments.",
                "1. Checkout with a card\n2. Submit payment\n3. Server error appears",
                "Order should complete.", "500 error, order missing.",
                "Firefox", "Laptop", "Payments", Severity.MAJOR, Frequency.OFTEN, null, BugStatus.NEW, daysAgo(3)));

        save(bug(shop, priya, lena, "Product image overlaps price on mobile view",
                "On narrow screens the product thumbnail overlaps the price label making it hard to read.",
                "1. Open a product page on a phone\n2. Notice image covers the price",
                "Image and price should not overlap.", "They overlap below 380px width.",
                "Safari", "Mobile", "UI/Frontend", Severity.MINOR, Frequency.SOMETIMES, null, BugStatus.TRIAGED, daysAgo(8)));

        save(bug(portal, tom, kai, "Cannot login after password reset",
                "After resetting my password through the email link, the new password is rejected on the login screen with 'invalid credentials'.",
                "1. Request password reset\n2. Set a new password via email link\n3. Try to login with new password",
                "Login succeeds with the new password.", "'Invalid credentials' error every time.",
                "Edge", "Desktop", "Authentication", Severity.MAJOR, Frequency.ALWAYS,
                "AuthController: bcrypt mismatch for user", BugStatus.RESOLVED, daysAgo(12)));

        save(bug(portal, priya, kai, "Dashboard loads slowly with large date ranges",
                "Selecting a 1-year range on the analytics dashboard takes 15+ seconds to load.",
                "1. Open analytics\n2. Select last 12 months",
                "Loads within a couple seconds.", "Takes 15-20 seconds, spinner hangs.",
                "Chrome", "Desktop", "Performance", Severity.MINOR, Frequency.OFTEN, null, BugStatus.TRIAGED, daysAgo(6)));

        save(bug(mob, tom, null, "App icon looks blurry",
                "icon blurry", "open app", "", "",
                null, null, "Mobile", Severity.TRIVIAL, Frequency.RARELY, null, BugStatus.NEW, daysAgo(2)));

        save(bug(shop, priya, null, "Session token leaked in URL after share",
                "When a user shares a product link the URL sometimes contains their session token, which is a security leak that could let others hijack the session.",
                "1. Login\n2. Open a product\n3. Use the Share button\n4. Inspect copied URL",
                "Shared URL contains no session data.", "URL includes ?sid=... token.",
                "Chrome", "Desktop", "Security", Severity.BLOCKER, Frequency.SOMETIMES,
                "Referer leak in share handler", BugStatus.NEW, daysAgo(1)));

        save(bug(portal, tom, kai, "Duplicate rows created when saving a report twice",
                "Rapidly clicking Save on a report creates two identical database rows instead of one.",
                "1. Edit a report\n2. Double-click Save quickly",
                "One record saved.", "Two identical records created.",
                "Firefox", "Desktop", "Database", Severity.MAJOR, Frequency.SOMETIMES, null, BugStatus.CLOSED, daysAgo(20)));

        // ----- project memberships (so role-scoping works out of the box) -----
        // every non-admin reporter/assignee from the seeded bugs becomes a member
        // of the project(s) they touched - admin doesn't need membership, sees everything
        seedMemberships();
    }

    // gives demo reporters/developers membership on the projects their seeded bugs touch
    private void seedMemberships() {
        Set<String> linked = new java.util.HashSet<>();
        for (Bug b : bugRepo.findAll()) {
            link(b.getReporter(), b.getProject(), linked);
            link(b.getAssignee(), b.getProject(), linked);
        }
    }

    private void link(User u, Project p, Set<String> linked) {
        if (u == null || p == null || u.getRole() == Role.ADMIN) return;
        if (linked.add(u.getId() + "|" + p.getId())
                && !membershipRepo.existsByUserAndProject(u, p)) {
            membershipRepo.save(new ProjectMembership(u, p));
        }
    }

    private User user(String name, String email, String pass, Role role, Set<String> skills, String color) {
        User u = new User(name, email, encoder.encode(pass), role);
        u.setSkills(new java.util.HashSet<>(skills));
        u.setColor(color);
        u.setEmailVerified(true);   // demo accounts are pre-verified
        return u;
    }

    private Bug bug(Project project, User reporter, User assignee, String title, String desc, String steps,
                    String expected, String actual, String browser, String device, String category,
                    Severity severity, Frequency frequency, String logs, BugStatus status, Instant createdAt) {
        Bug b = new Bug();
        b.setProject(project); b.setReporter(reporter); b.setAssignee(assignee);
        b.setTitle(title); b.setDescription(desc); b.setSteps(steps);
        b.setExpected(expected); b.setActual(actual);
        b.setBrowser(browser); b.setDevice(device); b.setCategory(category);
        b.setSeverity(severity); b.setFrequency(frequency); b.setLogs(logs);
        b.setStatus(status); b.setCreatedAt(createdAt);
        b.setUpdatedAt(status == BugStatus.RESOLVED || status == BugStatus.CLOSED
                ? createdAt.plus(2, ChronoUnit.DAYS) : createdAt);
        return b;
    }

    private void save(Bug b) {
        b.setQuality(qualityService.score(b));
        b.setPriority(priorityService.classify(b).level());
        Bug saved = bugRepo.save(b);
        saved.getActivities().add(new Activity(saved, b.getReporter(), "created", "Bug reported"));
        bugRepo.save(saved);
    }
}
