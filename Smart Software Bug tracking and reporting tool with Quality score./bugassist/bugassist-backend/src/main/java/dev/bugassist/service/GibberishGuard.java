package dev.bugassist.service;

import dev.bugassist.domain.Role;
import dev.bugassist.domain.User;
import dev.bugassist.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

// Extra: gibberish/placeholder blocking.
// records gibberish strikes in their OWN transaction. BugService rejects a gibberish report
// by throwing, which rolls back the report creation - but the strike/block must still stick,
// so it's committed separately here (REQUIRES_NEW) before that throw happens.
@Service
public class GibberishGuard {

    private static final int BLOCK_AT = 3;

    private final UserRepository userRepo;
    private final MailService mailService;

    public GibberishGuard(UserRepository userRepo, MailService mailService) {
        this.userRepo = userRepo;
        this.mailService = mailService;
    }

    public record Result(int strikes, boolean blocked) { }

    // add a strike; block + email admins on the third. Reloads the user fresh so it isn't
    // tangled up with the outer (about-to-roll-back) transaction.
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Result strike(String userId) {
        User u = userRepo.findById(userId).orElseThrow();
        u.setGibberishStrikes(u.getGibberishStrikes() + 1);
        boolean blocked = u.getGibberishStrikes() >= BLOCK_AT;
        if (blocked && !u.isBlocked()) {
            u.setBlocked(true);
            for (User admin : userRepo.findByRole(Role.ADMIN)) {
                mailService.send(admin.getEmail(),
                        "A user has been blocked for repeated invalid reports",
                        "The account " + u.getName() + " (" + u.getEmail() + ", id " + u.getId()
                        + ") was automatically blocked after " + u.getGibberishStrikes()
                        + " unreadable / placeholder bug reports. Review and unblock if appropriate.");
            }
        }
        userRepo.save(u);
        return new Result(u.getGibberishStrikes(), blocked);
    }

    // a decent report clears the counter
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void clear(String userId) {
        User u = userRepo.findById(userId).orElseThrow();
        if (u.getGibberishStrikes() > 0) {
            u.setGibberishStrikes(0);
            userRepo.save(u);
        }
    }
}
