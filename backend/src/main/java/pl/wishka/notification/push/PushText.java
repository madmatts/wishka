package pl.wishka.notification.push;

import java.util.Map;
import org.springframework.stereotype.Component;
import pl.wishka.common.i18n.Messages;
import pl.wishka.notification.api.NotificationType;
import pl.wishka.notification.application.DeliveryTarget;

/** The one sentence on the lock screen, in the recipient's language: {@code push.<TYPE>.body}, who and what. */
@Component
class PushText {

    /** Push services limit the whole payload to about 4 KB; a lock screen shows far less than this. */
    private static final int MAX_LENGTH = 300;

    private final Messages messages;

    PushText(Messages messages) {
        this.messages = messages;
    }

    String body(DeliveryTarget target) {
        String text = messages.get(key(target.type(), target.params()), target.params(), target.locale());
        return text.length() <= MAX_LENGTH ? text : text.substring(0, MAX_LENGTH - 1) + "…";
    }

    private static String key(NotificationType type, Map<String, String> params) {
        String key = "push." + type.name() + ".body";
        if (type == NotificationType.RESERVATION_DUE_SOON && "true".equals(params.get("dueToday"))) {
            return key + "Today";
        }
        boolean twoPrices = !params.getOrDefault("oldPrice", "").isEmpty()
                && !params.getOrDefault("newPrice", "").isEmpty();
        if (type == NotificationType.RESERVED_ITEM_CHANGED && "true".equals(params.get("priceChanged")) && twoPrices) {
            return key + "Price";
        }
        return key;
    }
}
