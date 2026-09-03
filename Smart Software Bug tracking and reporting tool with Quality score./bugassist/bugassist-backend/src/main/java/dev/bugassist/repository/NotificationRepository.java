package dev.bugassist.repository;

import dev.bugassist.domain.Notification;
import dev.bugassist.domain.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

// Extra (in-app notifications): queries behind the bell - recent list, unread count, mark-all-read.
public interface NotificationRepository extends JpaRepository<Notification, String> {

    // newest 50 for the bell dropdown
    List<Notification> findTop50ByRecipientOrderByCreatedAtDesc(User recipient);

    long countByRecipientAndReadFlagFalse(User recipient);

    // mark everything this user has as read in one statement (when they open the bell)
    @Modifying
    @Query("update Notification n set n.readFlag = true where n.recipient = :user and n.readFlag = false")
    int markAllRead(@Param("user") User user);
}
