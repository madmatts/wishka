package pl.wishka.notification.inapp;

import java.sql.Timestamp;
import java.time.Clock;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import pl.wishka.notification.application.AppPaths;
import pl.wishka.notification.application.Channel;
import pl.wishka.notification.application.DeliveryTarget;
import pl.wishka.notification.application.NotificationChannel;
import tools.jackson.databind.json.JsonMapper;

/** Puts notifications into the recipient's notification center. First, because it's the one that hardly ever fails. */
@Component
@Order(1)
public class InAppChannel implements NotificationChannel {

    /**
     * The parameters the notification center shows. Anything else (links, ids, addresses for email headers) isn't stored,
     * so a new parameter stays out until it's added here on purpose.
     */
    private static final Set<String> SHOWN = Set.of(
            "inviterName",
            "circleName",
            "memberName",
            "ownerName",
            "listName",
            "itemName",
            "count",
            "dueDate",
            "newName",
            "priceChanged",
            "oldPrice",
            "newPrice",
            "askerName",
            "askerEmail",
            "message");

    private final JdbcTemplate jdbc;
    private final JsonMapper json;
    private final AppPaths paths;
    private final Clock clock;

    public InAppChannel(JdbcTemplate jdbc, JsonMapper json, AppPaths paths, Clock clock) {
        this.jdbc = jdbc;
        this.json = json;
        this.paths = paths;
        this.clock = clock;
    }

    @Override
    public Channel channel() {
        return Channel.IN_APP;
    }

    @Override
    public boolean supports(DeliveryTarget target) {
        return target.userId() != null && !target.type().mandatory();
    }

    @Override
    public void deliver(DeliveryTarget target) {
        Map<String, String> shown = target.params().entrySet().stream()
                .filter(param ->
                        SHOWN.contains(param.getKey()) && !param.getValue().isEmpty())
                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
        jdbc.update(
                """
                insert into notifications (user_id, type, params, path, outbox_event_id, created_at, mentions)
                select ?, ?, ?::jsonb, ?, id, ?, mentions from outbox_events where id = ?
                on conflict (outbox_event_id) do nothing
                """,
                target.userId(),
                target.type().name(),
                json.writeValueAsString(shown),
                paths.of(target),
                Timestamp.from(clock.instant()),
                target.eventId());
    }
}
