package pl.wishka.notification.push;

import java.net.URI;
import java.security.GeneralSecurityException;
import java.util.List;
import java.util.Map;
import nl.martijndwars.webpush.HttpRequest;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import pl.wishka.common.config.AppProperties;
import pl.wishka.common.http.SafeHttpClient;
import pl.wishka.common.http.SafeHttpException;
import pl.wishka.notification.application.AppPaths;
import pl.wishka.notification.application.Channel;
import pl.wishka.notification.application.DeliveryTarget;
import pl.wishka.notification.application.NotificationChannel;
import pl.wishka.notification.push.PushSubscriptions.Subscription;
import tools.jackson.databind.json.JsonMapper;

/**
 * Web Push to every browser the recipient allowed. The endpoint is a URL the browser gave us, so it's called through
 * {@link SafeHttpClient} like every other user-supplied URL (golden rule 6).
 *
 * <p>A browser the push service no longer knows (404, 410) is forgotten. A temporary failure is retried only when no
 * browser got the message; otherwise a retry would show it twice on the ones that did.
 */
@Component
@Order(3)
public class WebPushChannel implements NotificationChannel {

    private static final Logger log = LoggerFactory.getLogger(WebPushChannel.class);
    private static final long MAX_RESPONSE = 16 * 1024;

    /** What the service worker shows; {@code path} opens on click, {@code tag} replaces a repeated delivery. */
    record Payload(String title, String body, String path, String tag) {}

    private enum Result {
        DELIVERED,
        DROPPED,
        TRY_AGAIN
    }

    private final PushSubscriptions subscriptions;
    private final SafeHttpClient http;
    private final PushText text;
    private final AppPaths paths;
    private final AppProperties app;
    private final JsonMapper json;
    private final @Nullable PushEncryption encryption;

    public WebPushChannel(
            PushSubscriptions subscriptions,
            SafeHttpClient http,
            PushText text,
            AppPaths paths,
            AppProperties app,
            JsonMapper json)
            throws GeneralSecurityException {
        this.subscriptions = subscriptions;
        this.http = http;
        this.text = text;
        this.paths = paths;
        this.app = app;
        this.json = json;
        PushKeys.registerProvider();
        this.encryption = app.push().enabled() ? new PushEncryption(app.push()) : null;
    }

    @Override
    public Channel channel() {
        return Channel.PUSH;
    }

    @Override
    public boolean supports(DeliveryTarget target) {
        return encryption != null && target.userId() != null && !target.type().mandatory();
    }

    @Override
    public void deliver(DeliveryTarget target) {
        List<Subscription> browsers = subscriptions.of(target.userId());
        if (browsers.isEmpty()) {
            return;
        }
        String payload = json.writeValueAsString(
                new Payload(app.name(), text.body(target), paths.of(target), "wishka-" + target.eventId()));
        List<Result> results =
                browsers.stream().map(browser -> send(browser, payload)).toList();
        if (results.contains(Result.TRY_AGAIN) && !results.contains(Result.DELIVERED)) {
            throw new IllegalStateException("No push service accepted the notification");
        }
    }

    private Result send(Subscription browser, String payload) {
        int status;
        try {
            HttpRequest request = encryption.request(browser, payload);
            status = http.post(
                            URI.create(request.getUrl()),
                            request.getBody(),
                            MAX_RESPONSE,
                            withoutContentLength(request.getHeaders()))
                    .status();
        } catch (SafeHttpException e) {
            if (e.reason() == SafeHttpException.Reason.URL_NOT_ALLOWED) {
                log.warn("Push subscription {} has an address that isn't allowed, removed", browser.id());
                subscriptions.gone(browser);
                return Result.DROPPED;
            }
            log.warn("Push to subscription {} failed: {}", browser.id(), e.reason());
            return Result.TRY_AGAIN;
        } catch (Exception e) {
            log.error("Could not encrypt a push for subscription {}", browser.id(), e);
            return Result.DROPPED;
        }
        if (status >= 200 && status < 300) {
            subscriptions.delivered(browser);
            return Result.DELIVERED;
        }
        if (status == 404 || status == 410) {
            subscriptions.gone(browser);
            return Result.DROPPED;
        }
        log.warn("Push service answered {} for subscription {}", status, browser.id());
        return status == 429 || status >= 500 ? Result.TRY_AGAIN : Result.DROPPED;
    }

    private static Map<String, String> withoutContentLength(Map<String, String> headers) {
        return headers.entrySet().stream()
                .filter(header -> !header.getKey().equalsIgnoreCase("Content-Length"))
                .collect(java.util.stream.Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
    }
}
