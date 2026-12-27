package pl.wishka.notification.web;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import pl.wishka.common.security.CurrentUserId;
import pl.wishka.notification.api.NotificationType;
import pl.wishka.notification.application.NotificationPreferences;
import pl.wishka.notification.application.NotificationPreferences.Preference;

/** Which event types arrive on which channel. The same list for everyone, so it says nothing about anyone's items. */
@RestController
@RequestMapping("/api/me/notification-preferences")
public class NotificationPreferencesController {

    private final NotificationPreferences preferences;

    public NotificationPreferencesController(NotificationPreferences preferences) {
        this.preferences = preferences;
    }

    public record PreferenceList(List<Preference> preferences) {}

    public record PreferenceRequest(
            @NotNull NotificationType type,
            @NotNull Boolean email,
            @NotNull Boolean inApp,
            @NotNull Boolean push) {}

    public record PreferencesRequest(
            @NotNull @Size(max = 50) List<@Valid @NotNull PreferenceRequest> preferences) {}

    @GetMapping
    public PreferenceList get(@CurrentUserId long userId) {
        return new PreferenceList(preferences.of(userId));
    }

    /** Changes the listed types and returns the whole table. */
    @PutMapping
    public PreferenceList update(@CurrentUserId long userId, @Valid @RequestBody PreferencesRequest request) {
        preferences.update(
                userId,
                request.preferences().stream()
                        .map(change -> new Preference(change.type(), change.email(), change.inApp(), change.push()))
                        .toList());
        return get(userId);
    }
}
