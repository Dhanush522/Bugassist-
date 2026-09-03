package dev.bugassist.service;

import dev.bugassist.domain.Notification;
import dev.bugassist.domain.Role;
import dev.bugassist.domain.User;
import dev.bugassist.repository.NotificationRepository;
import dev.bugassist.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

// Extra: in-app notifications (the bell). related to Optional (stretch): email notifications -
// same events (assignment, membership, approvals) can go out both ways.
// creates and reads the in-app notifications shown in the top-bar bell
@Service
public class NotificationService {

    private final NotificationRepository notificationRepo;
    private final UserRepository userRepo;

    public NotificationService(NotificationRepository notificationRepo, UserRepository userRepo) {
        this.notificationRepo = notificationRepo;
        this.userRepo = userRepo;
    }

    // drop a notification for one user (skips deleted accounts and null recipients)
    public void notify(User recipient, String message, String link) {
        if (recipient == null || recipient.isDeleted()) return;
        notificationRepo.save(new Notification(recipient, message, link));
    }

    // Extra: used by the admin-approval flow - ping every admin + PM when something needs them
    // fan the same message out to every active admin + project manager
    public void notifyManagers(String message, String link) {
        for (User u : userRepo.findByRole(Role.ADMIN)) notify(u, message, link);
        for (User u : userRepo.findByRole(Role.PROJECT_MANAGER)) notify(u, message, link);
    }

    public record NotificationDto(String id, String message, String link, boolean read, String createdAt) {
        static NotificationDto from(Notification n) {
            return new NotificationDto(n.getId(), n.getMessage(), n.getLink(), n.isRead(),
                    n.getCreatedAt().toString());
        }
    }

    public List<NotificationDto> myNotifications() {
        User me = ServiceSupport.currentUser();
        return notificationRepo.findTop50ByRecipientOrderByCreatedAtDesc(me).stream()
                .map(NotificationDto::from).toList();
    }

    public long unreadCount() {
        return notificationRepo.countByRecipientAndReadFlagFalse(ServiceSupport.currentUser());
    }

    @Transactional
    public void markAllRead() {
        notificationRepo.markAllRead(ServiceSupport.currentUser());
    }
}
