package pl.wishka.notification.application;

import java.net.URI;
import org.springframework.stereotype.Component;
import pl.wishka.common.config.AppProperties;
import pl.wishka.notification.api.NotificationEvent;

/** Where an in-app or push notification leads: a path inside the app, never an absolute or one-time link. */
@Component
public class AppPaths {

    private final String basePath;

    public AppPaths(AppProperties app) {
        String path = app.baseUrl().getPath();
        this.basePath = path == null || path.equals("/") ? "" : path;
    }

    public String of(DeliveryTarget target) {
        String explicit = target.params().get(NotificationEvent.APP_PATH);
        if (explicit != null) {
            return explicit;
        }
        if (target.type().containsSecrets() && !target.type().aboutReservation()) {
            throw new IllegalStateException(
                    target.type() + " has a one-time link and needs " + NotificationEvent.APP_PATH);
        }
        String actionUrl = target.params().get("actionUrl");
        String path = actionUrl == null ? "" : URI.create(actionUrl).getRawPath();
        return path.length() > basePath.length() ? path.substring(basePath.length()) : "/notifications";
    }
}
