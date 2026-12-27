package pl.wishka.notification.web;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import pl.wishka.common.security.CurrentUserId;
import pl.wishka.notification.inapp.NotificationCenter;
import pl.wishka.notification.inapp.NotificationCenter.NotificationPage;

/** The notification center: only what was addressed to the logged-in user. */
@RestController
@RequestMapping("/api/notifications")
public class NotificationController {

    private final NotificationCenter center;

    public NotificationController(NotificationCenter center) {
        this.center = center;
    }

    public record UnreadCount(long count) {}

    @GetMapping
    public NotificationPage list(
            @CurrentUserId long userId, @RequestParam(defaultValue = "" + Long.MAX_VALUE) long before) {
        return center.page(userId, before);
    }

    @GetMapping("/unread-count")
    public UnreadCount unreadCount(@CurrentUserId long userId) {
        return new UnreadCount(center.unreadCount(userId));
    }

    @PostMapping("/{id}/read")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void markRead(@CurrentUserId long userId, @PathVariable long id) {
        center.markRead(userId, id);
    }

    @PostMapping("/read-all")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void markAllRead(@CurrentUserId long userId) {
        center.markAllRead(userId);
    }
}
