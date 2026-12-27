package pl.wishka.notification.api;

import java.time.Instant;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * A notification to deliver.
 *
 * @param params values for the templates and messages, e.g. {@code actionUrl}
 * @param dedupKey optional key that makes publishing idempotent (a second event with the same key is ignored)
 * @param notBefore optional earliest delivery time, used to spread bulk sends (D-40); {@code null} = as soon as possible
 */
public record NotificationEvent(
        NotificationType type,
        Recipient recipient,
        Map<String, String> params,
        @Nullable String dedupKey,
        @Nullable Instant notBefore) {

    /**
     * Optional parameter: absolute URL that unsubscribes on a {@code POST}. Email gets the RFC 8058 one-click headers
     * for it, so mail clients can show their own "unsubscribe" button.
     */
    public static final String ONE_CLICK_UNSUBSCRIBE_URL = "oneClickUnsubscribeUrl";

    /** Required for types {@link NotificationType#aboutReservation() about a reservation}: the recipient guard needs it. */
    public static final String ITEM_ID = "itemId";

    /** Optional parameter: where replies to the email go, instead of nowhere. */
    public static final String REPLY_TO_EMAIL = "replyToEmail";

    /**
     * Optional parameter: the app page the in-app and push notification opens, e.g. {@code /invitations/7}. By default
     * it's the path of {@code actionUrl}. Required when {@code actionUrl} is a one-time link, which must not be stored.
     */
    public static final String APP_PATH = "appPath";

    public NotificationEvent {
        params = Map.copyOf(params);
    }

    public NotificationEvent(
            NotificationType type, Recipient recipient, Map<String, String> params, @Nullable String dedupKey) {
        this(type, recipient, params, dedupKey, null);
    }

    public static NotificationEvent of(NotificationType type, Recipient recipient, Map<String, String> params) {
        return new NotificationEvent(type, recipient, params, null, null);
    }
}
