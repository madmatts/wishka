package pl.wishka.notification.application;

import java.sql.Timestamp;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import pl.wishka.notification.api.NotificationEvent;
import pl.wishka.notification.api.NotificationPublisher;
import pl.wishka.notification.api.Recipient;
import tools.jackson.databind.json.JsonMapper;

@Service
public class OutboxNotificationPublisher implements NotificationPublisher {

    private final JdbcTemplate jdbc;
    private final JsonMapper json;
    private final OutboxRecipientGuard guard;

    public OutboxNotificationPublisher(JdbcTemplate jdbc, JsonMapper json, OutboxRecipientGuard guard) {
        this.jdbc = jdbc;
        this.json = json;
        this.guard = guard;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void publish(NotificationEvent event) {
        if (event.namesSomeoneUnknown()) {
            throw new IllegalArgumentException(event.type() + " names a person and needs mentioning(...)");
        }
        Long userId = null;
        String email = null;
        String locale = null;
        switch (event.recipient()) {
            case Recipient.User user -> userId = user.userId();
            case Recipient.Email guest -> {
                email = guest.email();
                locale = guest.locale().getLanguage();
            }
        }
        if (!guard.mayStore(event.type(), userId, event.params())) {
            return;
        }
        jdbc.update(
                """
                insert into outbox_events
                    (type, recipient_user_id, recipient_email, recipient_locale, payload, dedup_key, next_attempt_at,
                     mentions)
                values (?, ?, ?, ?, ?::jsonb, ?, coalesce(?::timestamptz, now()), ?::bigint[])
                on conflict (dedup_key) do nothing
                """,
                event.type().name(),
                userId,
                email,
                locale,
                json.writeValueAsString(Map.copyOf(event.params())),
                event.dedupKey(),
                event.notBefore() == null ? null : Timestamp.from(event.notBefore()),
                event.mentions().stream().map(String::valueOf).collect(Collectors.joining(",", "{", "}")));
    }
}
