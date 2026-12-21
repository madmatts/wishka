package pl.wishka.notification.application;

import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import pl.wishka.item.api.ItemLookup;
import pl.wishka.notification.api.NotificationEvent;
import pl.wishka.notification.api.NotificationType;

/**
 * Spoiler protection, layer 3 (golden rule 1): a notification about a reservation never goes to the item's owner, even
 * if a bug addresses it to them. Checked before the event is stored and again before it's delivered.
 */
@Component
class OutboxRecipientGuard {

    private static final Logger log = LoggerFactory.getLogger(OutboxRecipientGuard.class);

    private final ItemLookup items;
    private final NotificationProperties properties;

    OutboxRecipientGuard(ItemLookup items, NotificationProperties properties) {
        this.items = items;
        this.properties = properties;
    }

    /** Before storing. Tests make a blocked event fail loudly; in production it's dropped and logged. */
    boolean mayStore(NotificationType type, @Nullable Long recipientUserId, Map<String, String> params) {
        boolean allowed = mayReceive(type, recipientUserId, params);
        if (!allowed && properties.failOnSpoiler()) {
            throw new IllegalStateException("Spoiler: " + type + " addressed to the item's owner or to nobody known");
        }
        return allowed;
    }

    boolean mayReceive(NotificationType type, @Nullable Long recipientUserId, Map<String, String> params) {
        if (!type.aboutReservation()) {
            return true;
        }
        String itemId = params.get(NotificationEvent.ITEM_ID);
        boolean allowed = recipientUserId != null
                && itemId != null
                && items.ownerOf(Long.parseLong(itemId)).orElse(-1) != recipientUserId;
        if (!allowed) {
            log.error("SECURITY: blocked {} about item {} for user {} (spoiler)", type, itemId, recipientUserId);
        }
        return allowed;
    }
}
