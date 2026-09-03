package dev.bugassist.controller;

import dev.bugassist.service.NotificationService;
import dev.bugassist.service.NotificationService.NotificationDto;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

// Extra: in-app notifications - the endpoints the bell dropdown hits (list, unread count, mark-all-read)
@RestController
@RequestMapping("/api/notifications")
public class NotificationController {

    private final NotificationService notificationService;
    public NotificationController(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @GetMapping
    public List<NotificationDto> list() { return notificationService.myNotifications(); }

    @GetMapping("/unread-count")
    public Map<String, Long> unreadCount() {
        return Map.of("count", notificationService.unreadCount());
    }

    // called when the user opens the bell dropdown
    @PostMapping("/read-all")
    public void readAll() { notificationService.markAllRead(); }
}
